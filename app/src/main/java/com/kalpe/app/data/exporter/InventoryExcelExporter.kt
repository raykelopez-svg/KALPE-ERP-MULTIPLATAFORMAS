package com.kalpe.app.data.exporter

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import com.kalpe.app.data.model.Company
import com.kalpe.app.data.model.DeliveryNote
import com.kalpe.app.data.model.MachineryAsset
import com.kalpe.app.data.model.Product
import com.kalpe.app.data.model.SpecialService
import java.io.ByteArrayOutputStream
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

enum class InventoryExportGroup(
    val code: String,
    val label: String,
    val subtitle: String,
    val fileSlug: String
) {
    ALL_SEPARATED(
        code = "ALL_SEPARATED",
        label = "Todos Separados (Libro Multi-Hoja)",
        subtitle = "1 archivo Excel con hojas separadas: Resumen, Químicos/Limpieza, EPP/Uniformes, Productos y Materiales, Maquinarias y Servicios Especiales.",
        fileSlug = "Inventarios_Separados"
    ),
    QUIMICOS_LIMPIEZA(
        code = "QUIMICOS_LIMPIEZA",
        label = "Solo Químicos y Limpieza",
        subtitle = "Insumos de limpieza, químicos, desinfectantes, detergentes, bolsas y consumibles.",
        fileSlug = "Inventario_Quimicos_Limpieza"
    ),
    EPP_UNIFORMES(
        code = "EPP_UNIFORMES",
        label = "Solo EPP y Uniformes",
        subtitle = "Equipos de protección personal, botas, guantes, camisas, pantalones y dotación laboral.",
        fileSlug = "Inventario_EPP_Uniformes"
    ),
    MATERIALES_REPUESTOS(
        code = "MATERIALES_REPUESTOS",
        label = "Solo Productos y Materiales",
        subtitle = "Productos, materiales generales, herramientas, ferretería, repuestos y otros insumos técnicos.",
        fileSlug = "Inventario_Productos_y_Materiales"
    ),
    UNIFORMES_UN24(
        code = "UNIFORMES_UN24",
        label = "Solo Uniformes Nuevos",
        subtitle = "Dotación de uniformes nuevos con talla y existencias.",
        fileSlug = "Inventario_Uniformes_Nuevos"
    ),
    UNIFORMES_UM24(
        code = "UNIFORMES_UM24",
        label = "Solo Uniformes Usados",
        subtitle = "Dotación de uniformes usados o recuperados con talla, estado y existencias.",
        fileSlug = "Inventario_Uniformes_Usados"
    ),
    OFICINA(
        code = "OFICINA",
        label = "Solo Artículos de Oficina",
        subtitle = "Papelería, consumibles administrativos, tóner, carpetas y suministros de oficina.",
        fileSlug = "Inventario_Oficina"
    ),
    MAQUINARIAS(
        code = "MAQUINARIAS",
        label = "Solo Maquinarias y Equipos",
        subtitle = "Inventario de flota de maquinarias con código, ubicación actual y estado operativo.",
        fileSlug = "Inventario_Maquinarias"
    ),
    SERVICIOS_ESPECIALES(
        code = "SERVICIOS_ESPECIALES",
        label = "Solo Servicios Especiales",
        subtitle = "Trabajos eventuales/no fijos, notas de entrega/retorno vinculadas y rentabilidad.",
        fileSlug = "Servicios_Especiales"
    )
}

enum class ProductInventoryBucket(val label: String) {
    QUIMICOS_LIMPIEZA("Químicos y Limpieza"),
    EPP_UNIFORMES("EPP y Uniformes"),
    MATERIALES_REPUESTOS("Productos y Materiales")
}

enum class StockUnifiedCategory(val label: String, val storedCategory: String) {
    ALL("Todos", ""),
    MATERIALES("Productos y Materiales", "Productos y Materiales"),
    UNIFORMES_UN24("Uniformes Nuevos", "Uniformes Nuevos"),
    UNIFORMES_UM24("Uniformes Usados", "Uniformes Usados"),
    EPP("EPP", "EPP"),
    OFICINA("Oficina", "Oficina"),
    MAQUINARIA("Maquinaria", "Maquinaria")
}

object InventoryExcelExporter {

    const val XLSX_MIME = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"

    fun classifyProduct(product: Product): ProductInventoryBucket {
        val text = "${product.category} ${product.sku} ${product.description} ${product.specs}"
            .lowercase(Locale.ROOT)
        val eppKeywords = listOf(
            "epp", "uniforme", "bota", "guante", "camisa", "pantalon", "pantalón",
            "chemise", "franel", "casco", "lente", "gafa", "mascarilla", "tapaboca",
            "chaleco", "braga", "delantal", "gorra", "protector", "arnes", "arnés",
            "kimono", "bata", "zapato", "calzado", "seguridad"
        )
        if (eppKeywords.any { text.contains(it) }) {
            return ProductInventoryBucket.EPP_UNIFORMES
        }
        val chemKeywords = listOf(
            "quim", "quím", "limpi", "cloro", "desinf", "deterg", "jabon", "jabón",
            "cera", "aromat", "bolsa", "mopa", "escoba", "coleto", "cepillo", "toalla",
            "papel", "higien", "sanit", "desengras", "acido", "ácido", "shampoo",
            "lavaplat", "esponja", "paño", "microfibra", "trapo", "ambientador"
        )
        if (chemKeywords.any { text.contains(it) }) {
            return ProductInventoryBucket.QUIMICOS_LIMPIEZA
        }
        return ProductInventoryBucket.MATERIALES_REPUESTOS
    }

    fun classifyStockCategory(product: Product): StockUnifiedCategory {
        val cat = product.category.trim().lowercase(Locale.ROOT)
        val sku = product.sku.trim().lowercase(Locale.ROOT)
        val specs = product.specs.trim().lowercase(Locale.ROOT)
        val desc = product.description.trim().lowercase(Locale.ROOT)
        val tag = "$cat $sku $specs"

        // 1. Explicit warehouse / category tags take strict priority
        if (cat.contains("um24") || cat.contains("unifu") || sku.startsWith("um24") || sku.startsWith("unifu") || specs.contains("um24") || specs.contains("unifu") || (cat.contains("uniforme") && cat.contains("usad"))) {
            return StockUnifiedCategory.UNIFORMES_UM24
        }
        if (cat.contains("un24") || cat.contains("unifn") || sku.startsWith("un24") || sku.startsWith("unifn") || specs.contains("un24") || specs.contains("unifn") || (cat.contains("uniforme") && !cat.contains("usad"))) {
            return StockUnifiedCategory.UNIFORMES_UN24
        }
        if (cat.contains("epp") || sku.startsWith("epp-") || cat.contains("protecc") || cat.contains("seguridad")) {
            return StockUnifiedCategory.EPP
        }
        if (cat.contains("oficina") || cat.contains("papeler") || sku.startsWith("ofi-")) {
            return StockUnifiedCategory.OFICINA
        }
        if (cat.contains("maquinaria") || sku.startsWith("maq-")) {
            return StockUnifiedCategory.MAQUINARIA
        }

        // 2. Cleaning / chemical / janitorial materials guard: NEVER classify into Uniformes or Oficina
        val cleaningTokens = listOf(
            "quim", "quím", "cloro", "desinf", "deterg", "limpi", "jabon", "jabón",
            "mopa", "escoba", "bolsa", "cera", "coleto", "esponja", "microfibra",
            "trapo", "papel higien", "papel toalla", "servilleta", "toalla",
            "desengras", "ambientador", "hipoclor", "suaviz", "haragan", "haragán",
            "tobo", "cepillo", "pala", "recogedor", "dispensador", "atomizador",
            "galon", "galón", "acido", "ácido", "lavaplat", "shampoo"
        )
        if (cleaningTokens.any { desc.contains(it) || cat.contains(it) }) {
            return StockUnifiedCategory.MATERIALES
        }

        // 3. Explicit custom category that is neither EPP/Uniformes/Oficina stays under Materiales
        if (cat.isNotBlank() && !cat.contains("general") && !cat.contains("sin cat")) {
            return StockUnifiedCategory.MATERIALES
        }

        // 4. Fallback heuristic only for uncategorized items
        if (listOf("bota de seguridad", "botas de seguridad", "casco", "arnes", "arnés", "lente de seguridad", "chaleco reflect", "mascarilla", "tapaboca", "guante de nitrilo", "guante carnaza").any { tag.contains(it) || desc.contains(it) }) {
            return StockUnifiedCategory.EPP
        }
        if (listOf("uniforme", "chemise", "braga industrial", "pantalon jean", "pantalón jean").any { desc.contains(it) }) {
            return if (desc.contains("usad") || desc.contains("recuper")) StockUnifiedCategory.UNIFORMES_UM24 else StockUnifiedCategory.UNIFORMES_UN24
        }
        if (listOf("resma", "boligrafo", "bolígrafo", "carpeta", "toner", "tóner", "grapadora", "hoja carta", "hoja oficio").any { desc.contains(it) }) {
            return StockUnifiedCategory.OFICINA
        }
        return StockUnifiedCategory.MATERIALES
    }

    fun buildInventoryXlsx(
        company: Company,
        bcvRate: Double,
        products: List<Product>,
        machineryAssets: List<MachineryAsset>,
        specialServices: List<SpecialService>,
        deliveryNotes: List<DeliveryNote>,
        group: InventoryExportGroup = InventoryExportGroup.ALL_SEPARATED
    ): Pair<String, ByteArray> {
        val safeRate = bcvRate.coerceAtLeast(1.0)
        val dateStamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
        val companySlug = company.shortName
            .replace(Regex("[^A-Za-z0-9]"), "_")
            .replace(Regex("_+"), "_")
            .trim('_')
            .ifBlank { "Empresa" }
        val fileName = "${group.fileSlug}_${companySlug}_${dateStamp}.xlsx"

        val groupedProducts = products.groupBy { classifyProduct(it) }
        val quimicos = groupedProducts[ProductInventoryBucket.QUIMICOS_LIMPIEZA].orEmpty().sortedBy { it.sku }
        val epp = groupedProducts[ProductInventoryBucket.EPP_UNIFORMES].orEmpty().sortedBy { it.sku }
        val materiales = groupedProducts[ProductInventoryBucket.MATERIALES_REPUESTOS].orEmpty().sortedBy { it.sku }
        val companyMachinery = machineryAssets.filter { it.companyId.isBlank() || it.companyId == company.id }
            .sortedBy { it.code }
        val specialNotes = deliveryNotes.filter { it.isSpecialService() }

        val sheets = mutableListOf<SheetSpec>()

        if (group == InventoryExportGroup.ALL_SEPARATED) {
            sheets.add(
                buildSummarySheet(
                    company = company,
                    bcvRate = safeRate,
                    quimicos = quimicos,
                    epp = epp,
                    materiales = materiales,
                    machinery = companyMachinery,
                    specialServices = specialServices
                )
            )
        }

        if (group == InventoryExportGroup.ALL_SEPARATED || group == InventoryExportGroup.QUIMICOS_LIMPIEZA) {
            sheets.add(
                buildProductsSheet(
                    sheetName = "Quimicos_y_Limpieza",
                    title = "INVENTARIO DE QUÍMICOS Y LIMPIEZA — ${company.shortName}",
                    products = quimicos,
                    bcvRate = safeRate
                )
            )
        }
        if (group == InventoryExportGroup.ALL_SEPARATED || group == InventoryExportGroup.EPP_UNIFORMES) {
            sheets.add(
                buildProductsSheet(
                    sheetName = "EPP_y_Uniformes",
                    title = "INVENTARIO DE EPP Y UNIFORMES — ${company.shortName}",
                    products = epp,
                    bcvRate = safeRate
                )
            )
        }
        if (group == InventoryExportGroup.ALL_SEPARATED || group == InventoryExportGroup.MATERIALES_REPUESTOS) {
            sheets.add(
                buildProductsSheet(
                    sheetName = "Productos_y_Materiales",
                    title = "INVENTARIO DE PRODUCTOS Y MATERIALES — ${company.shortName}",
                    products = materiales,
                    bcvRate = safeRate
                )
            )
        }
        if (group == InventoryExportGroup.ALL_SEPARATED || group == InventoryExportGroup.UNIFORMES_UN24) {
            val nuevos = products.filter { classifyStockCategory(it) == StockUnifiedCategory.UNIFORMES_UN24 }.sortedBy { it.sku }
            if (nuevos.isNotEmpty() || group == InventoryExportGroup.UNIFORMES_UN24) {
                sheets.add(
                    buildProductsSheet(
                        sheetName = "Uniformes_Nuevos",
                        title = "INVENTARIO DE UNIFORMES NUEVOS — ${company.shortName}",
                        products = nuevos,
                        bcvRate = safeRate
                    )
                )
            }
        }
        if (group == InventoryExportGroup.ALL_SEPARATED || group == InventoryExportGroup.UNIFORMES_UM24) {
            val usados = products.filter { classifyStockCategory(it) == StockUnifiedCategory.UNIFORMES_UM24 }.sortedBy { it.sku }
            if (usados.isNotEmpty() || group == InventoryExportGroup.UNIFORMES_UM24) {
                sheets.add(
                    buildProductsSheet(
                        sheetName = "Uniformes_Usados",
                        title = "INVENTARIO DE UNIFORMES USADOS — ${company.shortName}",
                        products = usados,
                        bcvRate = safeRate
                    )
                )
            }
        }
        if (group == InventoryExportGroup.ALL_SEPARATED || group == InventoryExportGroup.OFICINA) {
            val office = products.filter { classifyStockCategory(it) == StockUnifiedCategory.OFICINA }.sortedBy { it.sku }
            if (office.isNotEmpty() || group == InventoryExportGroup.OFICINA) {
                sheets.add(
                    buildProductsSheet(
                        sheetName = "Articulos_Oficina",
                        title = "INVENTARIO DE OFICINA — ${company.shortName}",
                        products = office,
                        bcvRate = safeRate
                    )
                )
            }
        }
        if (group == InventoryExportGroup.ALL_SEPARATED || group == InventoryExportGroup.MAQUINARIAS) {
            sheets.add(
                buildMachinerySheet(
                    company = company,
                    machinery = companyMachinery
                )
            )
        }
        if (group == InventoryExportGroup.ALL_SEPARATED || group == InventoryExportGroup.SERVICIOS_ESPECIALES) {
            sheets.add(
                buildSpecialServicesSheet(
                    company = company,
                    bcvRate = safeRate,
                    specialServices = specialServices,
                    specialNotes = specialNotes
                )
            )
        }

        return fileName to buildXlsxBytes(sheets)
    }

    fun buildInventoryPreviewSheets(
        company: Company,
        bcvRate: Double,
        products: List<Product>,
        machineryAssets: List<MachineryAsset>,
        specialServices: List<SpecialService>,
        deliveryNotes: List<DeliveryNote>,
        group: InventoryExportGroup = InventoryExportGroup.ALL_SEPARATED
    ): List<com.kalpe.app.ui.components.ExportPreviewSheet> {
        val safeRate = bcvRate.coerceAtLeast(1.0)
        val groupedProducts = products.groupBy { classifyProduct(it) }
        val quimicos = groupedProducts[ProductInventoryBucket.QUIMICOS_LIMPIEZA].orEmpty().sortedBy { it.sku }
        val epp = groupedProducts[ProductInventoryBucket.EPP_UNIFORMES].orEmpty().sortedBy { it.sku }
        val materiales = groupedProducts[ProductInventoryBucket.MATERIALES_REPUESTOS].orEmpty().sortedBy { it.sku }
        val companyMachinery = machineryAssets.filter { it.companyId.isBlank() || it.companyId == company.id }
            .sortedBy { it.code }
        val specialNotes = deliveryNotes.filter { it.isSpecialService() }

        val sheets = mutableListOf<SheetSpec>()
        if (group == InventoryExportGroup.ALL_SEPARATED) {
            sheets.add(
                buildSummarySheet(
                    company = company,
                    bcvRate = safeRate,
                    quimicos = quimicos,
                    epp = epp,
                    materiales = materiales,
                    machinery = companyMachinery,
                    specialServices = specialServices
                )
            )
        }
        if (group == InventoryExportGroup.ALL_SEPARATED || group == InventoryExportGroup.QUIMICOS_LIMPIEZA) {
            sheets.add(
                buildProductsSheet(
                    sheetName = "Quimicos_y_Limpieza",
                    title = "INVENTARIO DE QUÍMICOS Y LIMPIEZA — ${company.shortName}",
                    products = quimicos,
                    bcvRate = safeRate
                )
            )
        }
        if (group == InventoryExportGroup.ALL_SEPARATED || group == InventoryExportGroup.EPP_UNIFORMES) {
            sheets.add(
                buildProductsSheet(
                    sheetName = "EPP_y_Uniformes",
                    title = "INVENTARIO DE EPP Y UNIFORMES — ${company.shortName}",
                    products = epp,
                    bcvRate = safeRate
                )
            )
        }
        if (group == InventoryExportGroup.ALL_SEPARATED || group == InventoryExportGroup.MATERIALES_REPUESTOS) {
            sheets.add(
                buildProductsSheet(
                    sheetName = "Productos_y_Materiales",
                    title = "INVENTARIO DE PRODUCTOS Y MATERIALES — ${company.shortName}",
                    products = materiales,
                    bcvRate = safeRate
                )
            )
        }
        if (group == InventoryExportGroup.ALL_SEPARATED || group == InventoryExportGroup.UNIFORMES_UN24) {
            val nuevos = products.filter { classifyStockCategory(it) == StockUnifiedCategory.UNIFORMES_UN24 }.sortedBy { it.sku }
            if (nuevos.isNotEmpty() || group == InventoryExportGroup.UNIFORMES_UN24) {
                sheets.add(
                    buildProductsSheet(
                        sheetName = "Uniformes_Nuevos",
                        title = "INVENTARIO DE UNIFORMES NUEVOS — ${company.shortName}",
                        products = nuevos,
                        bcvRate = safeRate
                    )
                )
            }
        }
        if (group == InventoryExportGroup.ALL_SEPARATED || group == InventoryExportGroup.UNIFORMES_UM24) {
            val usados = products.filter { classifyStockCategory(it) == StockUnifiedCategory.UNIFORMES_UM24 }.sortedBy { it.sku }
            if (usados.isNotEmpty() || group == InventoryExportGroup.UNIFORMES_UM24) {
                sheets.add(
                    buildProductsSheet(
                        sheetName = "Uniformes_Usados",
                        title = "INVENTARIO DE UNIFORMES USADOS — ${company.shortName}",
                        products = usados,
                        bcvRate = safeRate
                    )
                )
            }
        }
        if (group == InventoryExportGroup.ALL_SEPARATED || group == InventoryExportGroup.OFICINA) {
            val office = products.filter { classifyStockCategory(it) == StockUnifiedCategory.OFICINA }.sortedBy { it.sku }
            if (office.isNotEmpty() || group == InventoryExportGroup.OFICINA) {
                sheets.add(
                    buildProductsSheet(
                        sheetName = "Articulos_Oficina",
                        title = "INVENTARIO DE OFICINA — ${company.shortName}",
                        products = office,
                        bcvRate = safeRate
                    )
                )
            }
        }
        if (group == InventoryExportGroup.ALL_SEPARATED || group == InventoryExportGroup.MAQUINARIAS) {
            sheets.add(buildMachinerySheet(company = company, machinery = companyMachinery))
        }
        if (group == InventoryExportGroup.ALL_SEPARATED || group == InventoryExportGroup.SERVICIOS_ESPECIALES) {
            sheets.add(
                buildSpecialServicesSheet(
                    company = company,
                    bcvRate = safeRate,
                    specialServices = specialServices,
                    specialNotes = specialNotes
                )
            )
        }

        return sheets.map { spec ->
            val stringRows = spec.rows.filter { it.isNotEmpty() }.map { row ->
                row.map { cell ->
                    when (cell) {
                        is XlsxCell.Str -> cell.value
                        is XlsxCell.Num -> fmt2(cell.value)
                    }
                }
            }
            val headerIdx = stringRows.indexOfFirst { it.size >= 4 }.takeIf { it >= 0 } ?: 0
            val headers = stringRows.getOrNull(headerIdx).orEmpty()
            val dataRows = if (headerIdx + 1 < stringRows.size) stringRows.drop(headerIdx + 1) else emptyList()
            com.kalpe.app.ui.components.ExportPreviewSheet(
                sheetName = spec.name,
                headers = headers,
                rows = dataRows
            )
        }
    }

    fun shareXlsx(context: Context, fileName: String, bytes: ByteArray, subject: String): Result<Unit> = runCatching {
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        val file = File(dir, fileName)
        file.writeBytes(bytes)
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = XLSX_MIME
            putExtra(Intent.EXTRA_SUBJECT, subject)
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(intent, "Compartir Inventario Excel (.xlsx)").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
    }

    private fun buildSummarySheet(
        company: Company,
        bcvRate: Double,
        quimicos: List<Product>,
        epp: List<Product>,
        materiales: List<Product>,
        machinery: List<MachineryAsset>,
        specialServices: List<SpecialService>
    ): SheetSpec {
        val today = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.US).format(Date())
        val qVal = quimicos.sumOf { it.totalValueUsd() }
        val eVal = epp.sumOf { it.totalValueUsd() }
        val mVal = materiales.sumOf { it.totalValueUsd() }
        val totalVal = qVal + eVal + mVal
        val totalCritical = (quimicos + epp + materiales).count { it.belowMinimum() }

        val rows = mutableListOf<List<XlsxCell>>()
        rows.add(listOf(XlsxCell.Str("${company.name} — REPORTE DE INVENTARIOS SEPARADOS", style = 1)))
        rows.add(listOf(XlsxCell.Str("RIF: ${company.rif} | Almacén: ${company.warehouseName} | Tasa BCV: Bs. ${fmt2(bcvRate)} | Fecha: $today", style = 2)))
        rows.add(emptyList())
        rows.add(
            listOf(
                XlsxCell.Str("Inventario / Hoja", 1),
                XlsxCell.Str("Artículos / Equipos", 1),
                XlsxCell.Str("Unidades Totales", 1),
                XlsxCell.Str("En Stock Crítico", 1),
                XlsxCell.Str("Valoración USD", 1),
                XlsxCell.Str("Valoración Bs. (BCV)", 1)
            )
        )
        rows.add(summaryRow("1. Químicos y Limpieza", quimicos, bcvRate))
        rows.add(summaryRow("2. EPP y Uniformes", epp, bcvRate))
        rows.add(summaryRow("3. Productos y Materiales", materiales, bcvRate))
        rows.add(
            listOf(
                XlsxCell.Str("TOTAL INVENTARIO CONSUMIBLES", 1),
                XlsxCell.Num((quimicos.size + epp.size + materiales.size).toDouble(), 1),
                XlsxCell.Num((quimicos + epp + materiales).sumOf { it.currentStock }, 1),
                XlsxCell.Num(totalCritical.toDouble(), 1),
                XlsxCell.Num(totalVal, 1),
                XlsxCell.Num(totalVal * bcvRate, 1)
            )
        )
        rows.add(emptyList())
        rows.add(
            listOf(
                XlsxCell.Str("4. Maquinarias y Equipos (Activos)", 2),
                XlsxCell.Num(machinery.size.toDouble()),
                XlsxCell.Num(machinery.sumOf { it.quantity }),
                XlsxCell.Num(machinery.count { it.status != "OPERATIVA" }.toDouble()),
                XlsxCell.Str("Ver hoja Maquinarias_y_Equipos"),
                XlsxCell.Str("Operativas: ${machinery.count { it.status == "OPERATIVA" }}")
            )
        )
        rows.add(
            listOf(
                XlsxCell.Str("5. Servicios Especiales (No Fijos)", 2),
                XlsxCell.Num(specialServices.size.toDouble()),
                XlsxCell.Num(specialServices.count { it.status == "EN_EJECUCION" || it.status == "PROGRAMADO" }.toDouble()),
                XlsxCell.Num(0.0),
                XlsxCell.Num(specialServices.sumOf { it.billedAmountUsd }),
                XlsxCell.Num(specialServices.sumOf { it.billedAmountUsd } * bcvRate)
            )
        )

        return SheetSpec(
            name = "Resumen_Inventarios",
            colWidths = listOf(34, 18, 18, 18, 20, 24),
            rows = rows
        )
    }

    private fun summaryRow(label: String, items: List<Product>, bcvRate: Double): List<XlsxCell> {
        val valueUsd = items.sumOf { it.totalValueUsd() }
        return listOf(
            XlsxCell.Str(label),
            XlsxCell.Num(items.size.toDouble()),
            XlsxCell.Num(items.sumOf { it.currentStock }),
            XlsxCell.Num(items.count { it.belowMinimum() }.toDouble()),
            XlsxCell.Num(valueUsd),
            XlsxCell.Num(valueUsd * bcvRate)
        )
    }

    private fun buildProductsSheet(
        sheetName: String,
        title: String,
        products: List<Product>,
        bcvRate: Double
    ): SheetSpec {
        val rows = mutableListOf<List<XlsxCell>>()
        rows.add(listOf(XlsxCell.Str(title, style = 1)))
        rows.add(listOf(XlsxCell.Str("Total ítems: ${products.size} | Valor total: $${fmt2(products.sumOf { it.totalValueUsd() })} | Tasa BCV: Bs. ${fmt2(bcvRate)}", style = 2)))
        rows.add(emptyList())
        rows.add(
            listOf(
                XlsxCell.Str("Código SKU", 1),
                XlsxCell.Str("Rubro / Categoría", 1),
                XlsxCell.Str("Descripción", 1),
                XlsxCell.Str("UDM", 1),
                XlsxCell.Str("Stock Actual", 1),
                XlsxCell.Str("Stock Mínimo", 1),
                XlsxCell.Str("Estado Stock", 1),
                XlsxCell.Str("Costo Unit. USD", 1),
                XlsxCell.Str("IVA %", 1),
                XlsxCell.Str("Valor Total USD", 1),
                XlsxCell.Str("Valor Total Bs.", 1),
                XlsxCell.Str("Especificaciones", 1)
            )
        )
        products.forEach { p ->
            val valUsd = p.totalValueUsd()
            rows.add(
                listOf(
                    XlsxCell.Str(p.sku),
                    XlsxCell.Str(p.category),
                    XlsxCell.Str(p.description),
                    XlsxCell.Str(p.uom),
                    XlsxCell.Num(p.currentStock),
                    XlsxCell.Num(p.minStock),
                    XlsxCell.Str(if (p.belowMinimum()) "CRÍTICO" else "ÓPTIMO"),
                    XlsxCell.Num(p.averageCostUsd),
                    XlsxCell.Num(p.ivaPercent.toDouble()),
                    XlsxCell.Num(valUsd),
                    XlsxCell.Num(valUsd * bcvRate),
                    XlsxCell.Str(p.specs)
                )
            )
        }
        val totalValUsd = products.sumOf { it.totalValueUsd() }
        rows.add(
            listOf(
                XlsxCell.Str("TOTAL", 1),
                XlsxCell.Str("", 1),
                XlsxCell.Str("${products.size} artículos", 1),
                XlsxCell.Str("", 1),
                XlsxCell.Num(products.sumOf { it.currentStock }, 1),
                XlsxCell.Str("", 1),
                XlsxCell.Str("Críticos: ${products.count { it.belowMinimum() }}", 1),
                XlsxCell.Str("", 1),
                XlsxCell.Str("", 1),
                XlsxCell.Num(totalValUsd, 1),
                XlsxCell.Num(totalValUsd * bcvRate, 1),
                XlsxCell.Str("", 1)
            )
        )
        return SheetSpec(
            name = sheetName,
            colWidths = listOf(18, 18, 40, 10, 14, 14, 14, 16, 10, 16, 18, 30),
            rows = rows
        )
    }

    private fun buildMachinerySheet(
        company: Company,
        machinery: List<MachineryAsset>
    ): SheetSpec {
        val rows = mutableListOf<List<XlsxCell>>()
        rows.add(listOf(XlsxCell.Str("INVENTARIO DE MAQUINARIAS Y EQUIPOS — ${company.shortName}", style = 1)))
        rows.add(listOf(XlsxCell.Str("Total activos: ${machinery.size} | Operativas: ${machinery.count { it.status == "OPERATIVA" }} | Por Reparar: ${machinery.count { it.status == "POR_REPARAR" }}", style = 2)))
        rows.add(emptyList())
        rows.add(
            listOf(
                XlsxCell.Str("Código Activo", 1),
                XlsxCell.Str("Cód. Anterior", 1),
                XlsxCell.Str("Categoría", 1),
                XlsxCell.Str("Descripción", 1),
                XlsxCell.Str("Modelo / Marca", 1),
                XlsxCell.Str("Cantidad", 1),
                XlsxCell.Str("Ubicación Actual", 1),
                XlsxCell.Str("Estado", 1),
                XlsxCell.Str("Observaciones", 1)
            )
        )
        machinery.forEach { m ->
            rows.add(
                listOf(
                    XlsxCell.Str(m.code),
                    XlsxCell.Str(m.previousCode),
                    XlsxCell.Str(m.category),
                    XlsxCell.Str(m.description),
                    XlsxCell.Str(m.model),
                    XlsxCell.Num(m.quantity),
                    XlsxCell.Str(m.currentLocation),
                    XlsxCell.Str(m.statusEnum().label),
                    XlsxCell.Str(m.observations)
                )
            )
        }
        return SheetSpec(
            name = "Maquinarias_y_Equipos",
            colWidths = listOf(18, 16, 18, 34, 22, 12, 26, 16, 32),
            rows = rows
        )
    }

    private fun buildSpecialServicesSheet(
        company: Company,
        bcvRate: Double,
        specialServices: List<SpecialService>,
        specialNotes: List<DeliveryNote>
    ): SheetSpec {
        val rows = mutableListOf<List<XlsxCell>>()
        rows.add(listOf(XlsxCell.Str("SERVICIOS ESPECIALES (NO FIJOS) — ${company.shortName}", style = 1)))
        rows.add(listOf(XlsxCell.Str("Servicios registrados: ${specialServices.size} | Notas Entrega/Retorno vinculadas: ${specialNotes.size} | Tasa BCV: Bs. ${fmt2(bcvRate)}", style = 2)))
        rows.add(emptyList())
        rows.add(
            listOf(
                XlsxCell.Str("Código Servicio", 1),
                XlsxCell.Str("Cliente Eventual", 1),
                XlsxCell.Str("Ubicación / Sitio", 1),
                XlsxCell.Str("Descripción del Servicio", 1),
                XlsxCell.Str("Fecha", 1),
                XlsxCell.Str("Supervisor", 1),
                XlsxCell.Str("Estado", 1),
                XlsxCell.Str("Costo Est. USD", 1),
                XlsxCell.Str("Facturado USD", 1),
                XlsxCell.Str("Margen USD", 1),
                XlsxCell.Str("Facturado Bs.", 1),
                XlsxCell.Str("Notas", 1)
            )
        )
        specialServices.forEach { svc ->
            rows.add(
                listOf(
                    XlsxCell.Str(svc.serviceCode),
                    XlsxCell.Str(svc.clientName),
                    XlsxCell.Str(svc.siteLocation),
                    XlsxCell.Str(svc.serviceDescription),
                    XlsxCell.Str(svc.scheduledDate),
                    XlsxCell.Str(svc.supervisorName),
                    XlsxCell.Str(svc.statusEnum().label),
                    XlsxCell.Num(svc.estimatedCostUsd),
                    XlsxCell.Num(svc.billedAmountUsd),
                    XlsxCell.Num(svc.estimatedMarginUsd()),
                    XlsxCell.Num(svc.billedAmountUsd * bcvRate),
                    XlsxCell.Str(svc.notes)
                )
            )
        }
        return SheetSpec(
            name = "Servicios_Especiales",
            colWidths = listOf(18, 26, 24, 34, 14, 20, 16, 16, 16, 16, 18, 28),
            rows = rows
        )
    }

    // --- PURE KOTLIN OPENXML (.XLSX) BUILDER ---

    private sealed class XlsxCell(val style: Int) {
        class Str(val value: String, style: Int = 0) : XlsxCell(style)
        class Num(val value: Double, style: Int = 0) : XlsxCell(style)
    }

    private data class SheetSpec(
        val name: String,
        val colWidths: List<Int>,
        val rows: List<List<XlsxCell>>
    )

    private fun buildXlsxBytes(sheets: List<SheetSpec>): ByteArray {
        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zip ->
            writeZipEntry(zip, "[Content_Types].xml", buildContentTypesXml(sheets.size))
            writeZipEntry(zip, "_rels/.rels", ROOT_RELS_XML)
            writeZipEntry(zip, "xl/workbook.xml", buildWorkbookXml(sheets))
            writeZipEntry(zip, "xl/_rels/workbook.xml.rels", buildWorkbookRelsXml(sheets.size))
            writeZipEntry(zip, "xl/styles.xml", STYLES_XML)
            sheets.forEachIndexed { idx, sheet ->
                writeZipEntry(zip, "xl/worksheets/sheet${idx + 1}.xml", buildSheetXml(sheet))
            }
        }
        return baos.toByteArray()
    }

    private fun writeZipEntry(zip: ZipOutputStream, path: String, xml: String) {
        zip.putNextEntry(ZipEntry(path))
        zip.write(xml.toByteArray(Charsets.UTF_8))
        zip.closeEntry()
    }

    private fun buildContentTypesXml(sheetCount: Int): String = buildString {
        append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        append("""<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">""")
        append("""<Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>""")
        append("""<Default Extension="xml" ContentType="application/xml"/>""")
        append("""<Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>""")
        append("""<Override PartName="/xl/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/>""")
        for (i in 1..sheetCount) {
            append("""<Override PartName="/xl/worksheets/sheet$i.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>""")
        }
        append("</Types>")
    }

    private fun buildWorkbookXml(sheets: List<SheetSpec>): String = buildString {
        append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        append("""<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">""")
        append("<sheets>")
        sheets.forEachIndexed { idx, sheet ->
            val safeName = xmlEscape(sheet.name.replace(Regex("[\\\\/?*\\[\\]:]"), "_").take(31))
            append("""<sheet name="$safeName" sheetId="${idx + 1}" r:id="rId${idx + 1}"/>""")
        }
        append("</sheets></workbook>")
    }

    private fun buildWorkbookRelsXml(sheetCount: Int): String = buildString {
        append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        append("""<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">""")
        for (i in 1..sheetCount) {
            append("""<Relationship Id="rId$i" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet$i.xml"/>""")
        }
        append("""<Relationship Id="rId${sheetCount + 1}" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>""")
        append("</Relationships>")
    }

    private fun buildSheetXml(sheet: SheetSpec): String = buildString {
        append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        append("""<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">""")
        if (sheet.colWidths.isNotEmpty()) {
            append("<cols>")
            sheet.colWidths.forEachIndexed { idx, width ->
                append("""<col min="${idx + 1}" max="${idx + 1}" width="$width" customWidth="1"/>""")
            }
            append("</cols>")
        }
        append("<sheetData>")
        sheet.rows.forEachIndexed { rowIdx, cells ->
            val r = rowIdx + 1
            if (cells.isEmpty()) {
                append("""<row r="$r"/>""")
            } else {
                append("""<row r="$r">""")
                cells.forEachIndexed { colIdx, cell ->
                    val ref = "${colLetter(colIdx)}$r"
                    val styleAttr = if (cell.style > 0) """ s="${cell.style}"""" else ""
                    when (cell) {
                        is XlsxCell.Str -> {
                            append("""<c r="$ref" t="inlineStr"$styleAttr><is><t xml:space="preserve">${xmlEscape(cell.value)}</t></is></c>""")
                        }
                        is XlsxCell.Num -> {
                            val numStr = if (cell.value.isFinite()) {
                                String.format(Locale.US, "%.2f", cell.value)
                            } else "0"
                            append("""<c r="$ref"$styleAttr><v>$numStr</v></c>""")
                        }
                    }
                }
                append("</row>")
            }
        }
        append("</sheetData></worksheet>")
    }

    private fun colLetter(index: Int): String {
        var n = index
        val sb = StringBuilder()
        while (n >= 0) {
            sb.insert(0, ('A'.code + (n % 26)).toChar())
            n = (n / 26) - 1
        }
        return sb.toString()
    }

    private fun xmlEscape(text: String): String = text
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&apos;")

    private fun fmt2(v: Double): String = String.format(Locale.US, "%.2f", v)

    private const val ROOT_RELS_XML =
        """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""" +
            """<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">""" +
            """<Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>""" +
            """</Relationships>"""

    // Style 0 = regular, Style 1 = bold white on corporate navy header, Style 2 = bold slate subtitle
    private const val STYLES_XML =
        """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""" +
            """<styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">""" +
            """<fonts count="3">""" +
            """<font><sz val="10"/><name val="Calibri"/></font>""" +
            """<font><b/><sz val="10"/><color rgb="FFFFFFFF"/><name val="Calibri"/></font>""" +
            """<font><b/><sz val="10"/><color rgb="FF1E3A5F"/><name val="Calibri"/></font>""" +
            """</fonts>""" +
            """<fills count="3">""" +
            """<fill><patternFill patternType="none"/></fill>""" +
            """<fill><patternFill patternType="gray125"/></fill>""" +
            """<fill><patternFill patternType="solid"><fgColor rgb="FF0D2847"/><bgColor indexed="64"/></patternFill></fill>""" +
            """</fills>""" +
            """<borders count="1"><border><left/><right/><top/><bottom/><diagonal/></border></borders>""" +
            """<cellStyleXfs count="1"><xf numFmtId="0" fontId="0" fillId="0" borderId="0"/></cellStyleXfs>""" +
            """<cellXfs count="3">""" +
            """<xf numFmtId="0" fontId="0" fillId="0" borderId="0" xfId="0"/>""" +
            """<xf numFmtId="0" fontId="1" fillId="2" borderId="0" xfId="0" applyFont="1" applyFill="1"/>""" +
            """<xf numFmtId="0" fontId="2" fillId="0" borderId="0" xfId="0" applyFont="1"/>""" +
            """</cellXfs>""" +
            """</styleSheet>"""
}
