package com.kalpe.app.data.importer

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Xml
import com.kalpe.app.data.model.DotationFrequency
import com.kalpe.app.data.model.LogisticsMode
import com.kalpe.app.data.model.MachineryStatus
import com.kalpe.app.data.model.WorkerStatus
import org.xmlpull.v1.XmlPullParser
import java.io.ByteArrayInputStream
import java.io.InputStream
import java.text.Normalizer
import java.util.Locale
import java.util.zip.ZipInputStream

enum class ImportEntityType(val label: String, val fileName: String, val description: String) {
    PRODUCTS(
        label = "Catálogo de Productos",
        fileName = "plantilla_catalogo_productos.csv",
        description = "Códigos SKU exactos, rubro, descripción, UDM, IVA, costo USD, stock mínimo y actual."
    ),
    SUPPLIER_PRICES(
        label = "Precios por Proveedor",
        fileName = "plantilla_precios_proveedores.csv",
        description = "Matriz de precios USD por Código SKU y proveedor (con o sin IVA incluido)."
    ),
    SUPPLIERS(
        label = "Directorio Proveedores",
        fileName = "plantilla_proveedores_corredores.csv",
        description = "Proveedores con RIF, pago, mínimo Delivery Gratis, flete y corredor vial."
    ),
    CLIENT_DOTATIONS(
        label = "Dotaciones Clientes",
        fileName = "plantilla_dotaciones_clientes.csv",
        description = "Demanda mensual por Cliente/Sede y Código SKU para cálculo automático MRP."
    ),
    WORKERS(
        label = "Trabajadores EPP",
        fileName = "plantilla_trabajadores_epp.csv",
        description = "Personal (LISTADO_TRABAJADORES): Cédula, Nombre, Cargo, Centro de Trabajo, Empresa, Estado y tallas."
    ),
    MACHINERY(
        label = "Inventario Maquinarias",
        fileName = "plantilla_maquinarias.csv",
        description = "Equipos (INVENTARIO): Nuevo Código, Código Anterior, Servicio, Descripción, Modelo, Ubicación y Estado."
    )
}

data class ParsedSpreadsheet(
    val fileName: String,
    val sheets: Map<String, List<List<String>>>
) {
    val sheetNames: List<String> get() = sheets.keys.toList()
}

data class ParsedProductRow(
    val sku: String,
    val description: String,
    val category: String,
    val uom: String,
    val averageCostUsd: Double,
    val minStock: Double,
    val currentStock: Double,
    val ivaPercent: Int,
    val specs: String
)

data class ParsedSupplierPriceRow(
    val productSku: String,
    val productDescription: String,
    val supplierName: String,
    val unitPriceUsd: Double,
    val includesIva: Boolean,
    val presentation: String,
    val notes: String
)

data class ParsedSupplierRow(
    val name: String,
    val rif: String,
    val paymentTerms: String,
    val pricesIncludeIva: Boolean,
    val minOrderUsd: Double,
    val logisticsMode: LogisticsMode,
    val fixedFreightUsd: Double,
    val corridor: String,
    val distanceKm: Double,
    val travelMinutes: Int,
    val phone: String,
    val address: String = "",
    val mapsUrl: String = ""
)

data class ParsedDotationRow(
    val clientName: String,
    val productSku: String,
    val productDescription: String,
    val monthlyQuantity: Double,
    val frequency: DotationFrequency
)

data class ParsedWorkerRow(
    val cedula: String,
    val fullName: String,
    val role: String,
    val workCenter: String,
    val companyName: String,
    val status: WorkerStatus,
    val hireDate: String,
    val exitDate: String,
    val shirtSize: String,
    val pantsSize: String,
    val bootSize: String
)

data class ParsedMachineryRow(
    val code: String,
    val previousCode: String,
    val category: String,
    val description: String,
    val model: String,
    val quantity: Double,
    val currentLocation: String,
    val status: MachineryStatus,
    val observations: String
)

data class ParsedSpotQuoteRow(
    val sku: String,
    val description: String,
    val uom: String,
    val quantity: Double,
    val observation: String
)

data class ImportPreviewResult(
    val entityType: ImportEntityType,
    val sheetName: String,
    val detectedHeaders: List<String>,
    val products: List<ParsedProductRow> = emptyList(),
    val supplierPrices: List<ParsedSupplierPriceRow> = emptyList(),
    val suppliers: List<ParsedSupplierRow> = emptyList(),
    val dotations: List<ParsedDotationRow> = emptyList(),
    val workers: List<ParsedWorkerRow> = emptyList(),
    val machinery: List<ParsedMachineryRow> = emptyList(),
    val skippedRows: Int = 0,
    val warnings: List<String> = emptyList()
) {
    val validCount: Int
        get() = when (entityType) {
            ImportEntityType.PRODUCTS -> products.size
            ImportEntityType.SUPPLIER_PRICES -> supplierPrices.size
            ImportEntityType.SUPPLIERS -> suppliers.size
            ImportEntityType.CLIENT_DOTATIONS -> dotations.size
            ImportEntityType.WORKERS -> workers.size
            ImportEntityType.MACHINERY -> machinery.size
        }
}

object SpreadsheetParser {

    fun templateCsv(type: ImportEntityType): String = when (type) {
        ImportEntityType.PRODUCTS -> buildString {
            appendLine("Codigo_SKU,Descripcion,Rubro,UDM,Costo_USD,Stock_Min,Stock_Actual,IVA,Especificaciones")
            appendLine("QUI-CLOR-01,Cloro Concentrado Industrial 5.25%,Quimicos,GAL,4.10,20,14,16,Bidon 3.78L industrial")
            appendLine("LIM-MOP-09,Mopa Industrial Algodon 450g,Limpieza,UND,3.80,15,22,16,Repuesto profesional")
            appendLine("EPP-LEN-10,Lente de Seguridad Transparente,EPP,UND,2.20,25,18,16,Policarbonato antiempanante")
        }
        ImportEntityType.SUPPLIER_PRICES -> buildString {
            appendLine("Codigo_SKU,Descripcion,Proveedor,Precio_USD,Incluye_IVA,Presentacion,Notas")
            appendLine("QUI-CLOR-01,Cloro Concentrado Industrial 5.25%,\"Distribuidora Química del Este, C.A.\",3.95,NO,GAL,Lista mensual")
            appendLine("QUI-CLOR-01,Cloro Concentrado Industrial 5.25%,\"Mayorista Higiene & Limpieza Centro, C.A.\",4.15,NO,GAL,Entrega inmediata")
            appendLine("EPP-GUA-03,Guantes de Nitrilo Verde Industrial,\"Suministros EPP Industrial Venezuela, C.A.\",2.90,SI,PAR,Precio IVA incluido")
        }
        ImportEntityType.SUPPLIERS -> buildString {
            appendLine("Nombre,RIF,Condicion_Pago,Incluye_IVA,Minimo_Delivery_USD,Modalidad,Flete_USD,Corredor,Distancia_Km,Tiempo_Min,Telefono")
            appendLine("\"Distribuidora Quimica del Este, C.A.\",J-304455661,Credito 15d,NO,150,DELIVERY_GRATIS,0,Este Caracas - Boleita,9.5,25,0212-2345510")
            appendLine("\"Insumos Industriales Miranda, C.A.\",J-405512349,Contado,SI,200,DELIVERY_GRATIS,0,Guarenas - Guatire,24,45,0212-3614420")
        }
        ImportEntityType.CLIENT_DOTATIONS -> buildString {
            appendLine("Cliente_Sede,Codigo_SKU,Descripcion,Cantidad_Mensual,Frecuencia")
            appendLine("TORRE CORPORATIVA CENTRO,QUI-CLOR-01,Cloro Concentrado Industrial 5.25%,12,MENSUAL")
            appendLine("TORRE CORPORATIVA CENTRO,LIM-BOL-05,Bolsas de Basura 150L Calibre Grueso,10,MENSUAL")
            appendLine("PLANTA INDUSTRIAL NORTE,EPP-GUA-03,Guantes de Nitrilo Verde Industrial,16,MENSUAL")
            appendLine("SEDE LOGISTICA ESTE,QUI-DESI-02,Desinfectante Multiuso Pino/Lavanda,8,BIMESTRAL")
        }
        ImportEntityType.WORKERS -> buildString {
            appendLine("Cedula,Nombre_Completo,Cargo,Centro_de_Trabajo,Empresa,Estado,Fecha_Ingreso,Fecha_Retiro,Talla_Camisa,Talla_Pantalon,Talla_Botas")
            appendLine("V-00001001,Juan Carlos Perez,Operario de Limpieza,SEDE CENTRAL,EMPRESA DEMO,ACTIVO,2024-03-10,,L,34,42")
            appendLine("V-00001002,Maria Alejandra Gonzalez,Supervisora de Sede,PLANTA NORTE,EMPRESA DEMO,ACTIVO,2023-07-01,,M,30,38")
            appendLine("V-00001003,Luis Alberto Ramirez,Operario de Planta,CENTRO LOGISTICO,EMPRESA DEMO,ACTIVO,2024-01-15,,XL,36,43")
        }
        ImportEntityType.MACHINERY -> buildString {
            appendLine("NUEVO CODIGO,CODIGO ANTERIOR,SERVICIO,DESCRIPCION,MODELO,CANTIDAD,UBICACION,ESTADO,OBSERVACIONES")
            appendLine("KP-AS-010,ASP-04,ASPIRADORA,Aspiradora Industrial Polvo/Agua 30L,MODELO 30L,1,SEDE CENTRAL,OPERATIVA,Motor y filtros ok")
            appendLine("KP-PL-004,PUL-02,PULIDORA LENTA,Pulidora Rotativa Baja Velocidad 17\",MODELO 17P,1,PLANTA NORTE,OPERATIVA,Incluye porta pad")
            appendLine("KP-HG-001,HID-01,HIDROJET A GASOLINA,Hidrojet Industrial 3000 PSI,MODELO 3000,1,ALMACEN PRINCIPAL,POR_REPARAR,Requiere cambio de sellos")
        }
    }

    data class ImportFormatSpec(
        val entityType: ImportEntityType,
        val acceptedFormats: String,
        val requiredColumns: List<String>,
        val optionalColumns: List<String>,
        val exampleSummary: String,
        val validationRules: String
    )

    fun formatSpec(type: ImportEntityType): ImportFormatSpec = when (type) {
        ImportEntityType.PRODUCTS -> ImportFormatSpec(
            entityType = type,
            acceptedFormats = ".xlsx, .xls, .csv, .txt, .json (o PDF / imagen vía Extractor IA)",
            requiredColumns = listOf("Codigo_SKU", "Descripcion"),
            optionalColumns = listOf("Rubro", "UDM", "Costo_USD", "Stock_Min", "Stock_Actual", "IVA", "Especificaciones"),
            exampleSummary = "QUI-CLOR-01 | Cloro Concentrado 5.25% | Quimicos | GAL | 4.10 | 20 | 14 | 16",
            validationRules = "Si un SKU ya existe en la empresa activa, la importación actualiza sus costos/stock sin duplicar."
        )
        ImportEntityType.SUPPLIER_PRICES -> ImportFormatSpec(
            entityType = type,
            acceptedFormats = ".xlsx, .xls, .csv, .txt, .json (o PDF / lista de precios vía IA)",
            requiredColumns = listOf("Codigo_SKU", "Proveedor", "Precio_USD"),
            optionalColumns = listOf("Descripcion", "Incluye_IVA (SI/NO)", "Presentacion", "Notas"),
            exampleSummary = "QUI-CLOR-01 | Cloro Concentrado | Distribuidora del Este | 3.95 | NO | GAL",
            validationRules = "Incluye_IVA acepta SI/NO; los precios con IVA se normalizan a base neta para comparar proveedores."
        )
        ImportEntityType.SUPPLIERS -> ImportFormatSpec(
            entityType = type,
            acceptedFormats = ".xlsx, .xls, .csv, .txt, .json (o ficha PDF/imagen vía IA)",
            requiredColumns = listOf("Nombre", "RIF"),
            optionalColumns = listOf(
                "Condicion_Pago", "Incluye_IVA", "Minimo_Delivery_USD", "Modalidad",
                "Flete_USD", "Corredor", "Distancia_Km", "Tiempo_Min", "Telefono", "Direccion", "Maps_URL"
            ),
            exampleSummary = "Distribuidora Química | J-304455661 | Credito 15d | DELIVERY_GRATIS | 150 | Boleita | 0212-2345510",
            validationRules = "Modalidad: DELIVERY_GRATIS, FLETE_FIJO o RETIRO_TIENDA. Incluye enlace Maps/dirección exacta para rutas."
        )
        ImportEntityType.CLIENT_DOTATIONS -> ImportFormatSpec(
            entityType = type,
            acceptedFormats = ".xlsx, .xls, .csv, .txt, .json (o contrato PDF vía IA)",
            requiredColumns = listOf("Cliente_Sede", "Codigo_SKU", "Cantidad_Mensual"),
            optionalColumns = listOf("Descripcion", "Frecuencia (MENSUAL, BIMESTRAL, TRIMESTRAL, CUATRIMESTRAL, SEMESTRAL, ANUAL)"),
            exampleSummary = "BIMBO PLANTA GUARENAS | QUI-CLOR-01 | Cloro Concentrado | 12 | MENSUAL",
            validationRules = "Cada cliente se agrupa por nombre y programa su proyección MRP según su frecuencia de entrega."
        )
        ImportEntityType.WORKERS -> ImportFormatSpec(
            entityType = type,
            acceptedFormats = ".xlsx, .xls, .csv, .txt, .json (o nómina PDF/imagen vía IA)",
            requiredColumns = listOf("Cedula", "Nombre_Completo"),
            optionalColumns = listOf("Cargo", "Centro_de_Trabajo", "Empresa", "Estado (ACTIVO/INACTIVO)", "Fecha_Ingreso", "Fecha_Retiro", "Talla_Camisa", "Talla_Pantalon", "Talla_Botas"),
            exampleSummary = "V-00001001 | Juan Carlos Perez | Operario | SEDE CENTRAL | EMPRESA DEMO | ACTIVO | L | 34 | 42",
            validationRules = "La cédula identifica al trabajador de forma única para evitar registros repetidos."
        )
        ImportEntityType.MACHINERY -> ImportFormatSpec(
            entityType = type,
            acceptedFormats = ".xlsx, .xls, .csv, .txt, .json (o inventario PDF/imagen vía IA)",
            requiredColumns = listOf("NUEVO CODIGO", "DESCRIPCION"),
            optionalColumns = listOf("CODIGO ANTERIOR", "SERVICIO", "MODELO", "CANTIDAD", "UBICACION", "ESTADO (OPERATIVA/POR_REPARAR/SIN_REPARACION)", "OBSERVACIONES"),
            exampleSummary = "KP-AS-010 | ASP-04 | ASPIRADORA | Aspiradora 30L | MODELO 30L | 1 | SEDE CENTRAL | OPERATIVA",
            validationRules = "El código de activo identifica el equipo en traslados (TR), retiros (RT) y cronogramas."
        )
    }

    fun readFromUri(context: Context, uri: Uri): ParsedSpreadsheet {
        val name = queryDisplayName(context, uri) ?: "archivo_importacion"
        val rawBytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            ?: throw IllegalStateException("No se pudo leer el archivo seleccionado.")
        return readFromBytes(name, rawBytes)
    }

    fun readFromBytes(fileName: String, rawBytes: ByteArray): ParsedSpreadsheet {
        val lower = fileName.lowercase(Locale.ROOT)
        require(rawBytes.isNotEmpty()) { "El archivo seleccionado está vacío." }

        val isZipHeader = rawBytes.size >= 4 &&
            rawBytes[0] == 0x50.toByte() && rawBytes[1] == 0x4B.toByte()

        if (isZipHeader || lower.endsWith(".xlsx") || lower.endsWith(".xlsm")) {
            return parseXlsxBytes(fileName, rawBytes)
        }

        val text = decodeTextBytes(rawBytes)
        val trimmed = text.trimStart()
        return when {
            lower.endsWith(".json") || trimmed.startsWith("{") || trimmed.startsWith("[") -> {
                ParsedSpreadsheet(
                    fileName = fileName,
                    sheets = linkedMapOf("JSON" to parseJsonText(text))
                )
            }
            trimmed.startsWith("<?xml", ignoreCase = true) || trimmed.contains("<Workbook", ignoreCase = true) -> {
                val xmlSheets = parseExcelXmlText(text)
                if (xmlSheets.isNotEmpty()) {
                    ParsedSpreadsheet(fileName = fileName, sheets = xmlSheets)
                } else {
                    ParsedSpreadsheet(fileName = fileName, sheets = linkedMapOf("Datos" to parseDelimitedText(text)))
                }
            }
            else -> {
                val sheetLabel = if (lower.endsWith(".txt")) "TXT" else "CSV"
                ParsedSpreadsheet(
                    fileName = fileName,
                    sheets = linkedMapOf(sheetLabel to parseDelimitedText(text))
                )
            }
        }
    }

    fun parseCsvText(text: String, name: String = "Pegado_CSV"): ParsedSpreadsheet =
        ParsedSpreadsheet(
            fileName = name,
            sheets = linkedMapOf("CSV" to parseDelimitedText(text))
        )

    fun suggestBestSheet(spreadsheet: ParsedSpreadsheet, entityType: ImportEntityType): String {
        val names = spreadsheet.sheetNames
        if (names.isEmpty()) return ""
        val preferredKeywords = when (entityType) {
            ImportEntityType.PRODUCTS -> listOf("lista_precios", "producto", "catalogo", "stock_inicial", "profit")
            ImportEntityType.SUPPLIER_PRICES -> listOf("lista_precios", "precio", "cotizacion")
            ImportEntityType.SUPPLIERS -> listOf("directorio_proveedores", "proveedor")
            ImportEntityType.CLIENT_DOTATIONS -> listOf("dotacion", "cliente", "sede", "requerimiento")
            ImportEntityType.WORKERS -> listOf("listado_trabajadores", "trabajador", "personal", "nomina", "empleado")
            ImportEntityType.MACHINERY -> listOf("inventario", "maquinaria", "equipo", "activo", "flota")
        }
        for (kw in preferredKeywords) {
            val hit = names.firstOrNull { normalizeKey(it).contains(kw) }
            if (hit != null) return hit
        }
        return names.first()
    }

    fun buildPreview(
        spreadsheet: ParsedSpreadsheet,
        sheetName: String,
        entityType: ImportEntityType
    ): ImportPreviewResult {
        val rows = spreadsheet.sheets[sheetName].orEmpty()
        if (rows.isEmpty()) {
            return ImportPreviewResult(
                entityType = entityType,
                sheetName = sheetName,
                detectedHeaders = emptyList(),
                warnings = listOf("La hoja '$sheetName' no contiene datos.")
            )
        }

        return when (entityType) {
            ImportEntityType.PRODUCTS -> parseProductsSheet(sheetName, rows)
            ImportEntityType.SUPPLIER_PRICES -> parseSupplierPricesSheet(sheetName, rows)
            ImportEntityType.SUPPLIERS -> parseSuppliersSheet(sheetName, rows)
            ImportEntityType.CLIENT_DOTATIONS -> parseDotationsSheet(sheetName, rows)
            ImportEntityType.WORKERS -> parseWorkersSheet(sheetName, rows)
            ImportEntityType.MACHINERY -> parseMachinerySheet(sheetName, rows)
        }
    }

    /**
     * Parses a batch spot quotation requirement sheet (CSV or XLSX, e.g. 03_REQUERIMIENTO)
     * returning the detected sheet name and valid requirement lines.
     */
    fun parseSpotRequirementLot(spreadsheet: ParsedSpreadsheet): Pair<String, List<ParsedSpotQuoteRow>> {
        val chosenSheet = spreadsheet.sheetNames.firstOrNull { name ->
            val n = normalizeKey(name)
            n.contains("requerimiento") || n.contains("pedido") || n.contains("solicitud") || n.contains("lote")
        } ?: spreadsheet.sheetNames.firstOrNull() ?: return "" to emptyList()

        val rows = spreadsheet.sheets[chosenSheet].orEmpty()
        if (rows.isEmpty()) return chosenSheet to emptyList()

        val headerIdx = findHeaderRowIndex(rows, listOf("codigo", "sku", "cantidad", "cant", "descripcion", "producto"))
        val headerRow = rows.getOrNull(headerIdx).orEmpty()
        val normHeaders = headerRow.map { normalizeKey(it) }

        val idxSku = findCol(normHeaders, listOf("codigo", "codigo_sku", "sku", "cod_art", "cod", "item")) ?: 1
        val idxDesc = findCol(normHeaders, listOf("descripcion", "producto", "articulo", "insumo", "nombre"))
        val idxUom = findCol(normHeaders, listOf("udm", "unidad", "um", "presentacion"))
        val idxQty = findCol(normHeaders, listOf("cantidad", "cant_solicitada", "cant", "qty", "solicitar", "requerido")) ?: 2
        val idxObs = findCol(normHeaders, listOf("observacion", "notas", "motivo", "uso", "detalle", "referencia"))

        val parsed = mutableListOf<ParsedSpotQuoteRow>()
        for (r in (headerIdx + 1) until rows.size) {
            val row = rows[r]
            if (row.all { it.isBlank() }) continue
            val firstCell = row.firstOrNull().orEmpty().trim()
            if (firstCell.equals("TOT", ignoreCase = true) || firstCell.startsWith("TOTAL", ignoreCase = true)) break

            val rawSku = row.getOrNull(idxSku).orEmpty().trim().uppercase(Locale.ROOT)
            val qty = parseDouble(row.getOrNull(idxQty)) ?: 0.0
            if (rawSku.isBlank() || qty <= 0.0) continue
            if (rawSku.startsWith("TOTAL") || rawSku == "N°" || rawSku == "#") continue

            val desc = idxDesc?.let { row.getOrNull(it) }.orEmpty().trim().take(160)
            val uom = idxUom?.let { row.getOrNull(it) }.orEmpty().trim().ifBlank { "UND" }.uppercase(Locale.ROOT).take(16)
            val obs = idxObs?.let { row.getOrNull(it) }.orEmpty().trim().take(180)
            parsed.add(
                ParsedSpotQuoteRow(
                    sku = rawSku.take(40),
                    description = desc,
                    uom = uom,
                    quantity = qty,
                    observation = obs
                )
            )
        }
        return chosenSheet to parsed
    }

    private fun parseProductsSheet(sheetName: String, rows: List<List<String>>): ImportPreviewResult {
        val headerIdx = findHeaderRowIndex(rows, listOf("codigo", "sku", "cod", "profit", "descripcion", "producto", "articulo"))
        val headerRow = rows.getOrNull(headerIdx).orEmpty()
        val normHeaders = headerRow.map { normalizeKey(it) }

        val idxSku = findCol(normHeaders, listOf("codigo_profit", "cod_profit", "codigo", "sku", "cod_art", "cod", "item")) ?: 0
        val idxDesc = findCol(normHeaders, listOf("descripcion", "producto", "articulo", "nombre", "insumo")) ?: 1
        val idxCat = findCol(normHeaders, listOf("rubro", "categoria", "linea", "familia", "grupo"))
        val idxUom = findCol(normHeaders, listOf("udm", "unidad", "um", "presentacion", "empaque"))
        val idxCost = findCol(normHeaders, listOf("costo_usd", "costo", "precio_ref", "precio_usd", "precio", "valor"))
        val idxMin = findCol(normHeaders, listOf("stock_min", "minimo", "min", "punto_reorden"))
        val idxStock = findCol(normHeaders, listOf("stock_actual", "stock", "existencia", "inventario", "stock_inicial"))
        val idxIva = findCol(normHeaders, listOf("iva", "impuesto", "alicuota"))
        val idxSpecs = findCol(normHeaders, listOf("especificaciones", "specs", "detalle", "observacion", "notas"))
        val idxSize = findCol(normHeaders, listOf("talla", "size", "medida"))
        val idxCondition = findCol(normHeaders, listOf("condicion", "estado_prenda", "estado", "nuevo_usado"))

        val parsed = mutableListOf<ParsedProductRow>()
        val warnings = mutableListOf<String>()
        var skipped = 0

        for (r in (headerIdx + 1) until rows.size) {
            val row = rows[r]
            if (row.all { it.isBlank() }) continue
            val rawSku = row.getOrNull(idxSku).orEmpty().trim()
            if (rawSku.equals("TOT", ignoreCase = true) || rawSku.startsWith("TOTAL", ignoreCase = true)) break

            val sku = rawSku.uppercase(Locale.ROOT).take(40)
            val desc = row.getOrNull(idxDesc).orEmpty().trim().take(160)
            if (sku.isEmpty() || desc.length < 2) {
                skipped++
                continue
            }
            val rawCat = idxCat?.let { row.getOrNull(it) }.orEmpty().trim()
            val rawCond = idxCondition?.let { row.getOrNull(it) }.orEmpty().trim()
            val rawSize = idxSize?.let { row.getOrNull(it) }.orEmpty().trim()
            val sheetHint = sheetName.lowercase(Locale.ROOT)
            val combinedHint = "$rawCat $sku $desc $rawCond $sheetHint".lowercase(Locale.ROOT)
            val cat = when {
                rawCat.contains("um24", ignoreCase = true) || combinedHint.contains("um24") || combinedHint.contains("uniforme usado") -> "Uniformes Usados"
                rawCat.contains("un24", ignoreCase = true) || combinedHint.contains("un24") || combinedHint.contains("uniforme nuevo") -> "Uniformes Nuevos"
                rawCat.contains("oficina", ignoreCase = true) || sheetHint.contains("oficina") -> "Oficina"
                rawCat.contains("epp", ignoreCase = true) || sheetHint.contains("epp") -> "EPP"
                rawCat.isNotBlank() -> rawCat.take(60)
                else -> "Productos y Materiales"
            }
            val uom = idxUom?.let { row.getOrNull(it) }.orEmpty().trim().ifBlank { "UND" }.uppercase(Locale.ROOT).take(16)
            val cost = idxCost?.let { parseDouble(row.getOrNull(it)) }?.coerceAtLeast(0.0) ?: 0.0
            val minStk = idxMin?.let { parseDouble(row.getOrNull(it)) }?.coerceAtLeast(0.0) ?: 5.0
            val curStk = idxStock?.let { parseDouble(row.getOrNull(it)) }?.coerceAtLeast(0.0) ?: 0.0
            val ivaRaw = idxIva?.let { row.getOrNull(it) }.orEmpty().trim()
            val iva = when {
                ivaRaw.equals("0", ignoreCase = true) || ivaRaw.contains("exent", ignoreCase = true) || ivaRaw.equals("no", ignoreCase = true) -> 0
                else -> 16
            }
            val baseSpecs = idxSpecs?.let { row.getOrNull(it) }.orEmpty().trim()
            val specs = buildList {
                if (cat == "Uniformes Nuevos") add("NUEVO")
                if (cat == "Uniformes Usados") add("USADO")
                if (rawSize.isNotBlank()) add("Talla $rawSize")
                if (rawCond.isNotBlank()) add(rawCond)
                if (baseSpecs.isNotBlank()) add(baseSpecs)
            }.joinToString(" | ").ifBlank { "Sincronizado desde $sheetName" }.take(200)

            parsed.add(
                ParsedProductRow(
                    sku = sku,
                    description = desc,
                    category = cat,
                    uom = uom,
                    averageCostUsd = cost,
                    minStock = minStk,
                    currentStock = curStk,
                    ivaPercent = iva,
                    specs = specs
                )
            )
        }

        if (parsed.isEmpty()) {
            warnings.add("No se detectaron productos válidos. Verifica las columnas Codigo_SKU y Descripcion.")
        }
        return ImportPreviewResult(
            entityType = ImportEntityType.PRODUCTS,
            sheetName = sheetName,
            detectedHeaders = headerRow.filter { it.isNotBlank() }.take(12),
            products = parsed,
            skippedRows = skipped,
            warnings = warnings
        )
    }

    private fun parseSupplierPricesSheet(sheetName: String, rows: List<List<String>>): ImportPreviewResult {
        val headerIdx = findHeaderRowIndex(rows, listOf("codigo", "sku", "proveedor", "precio"))
        val headerRow = rows.getOrNull(headerIdx).orEmpty()
        val normHeaders = headerRow.map { normalizeKey(it) }

        val idxSku = findCol(normHeaders, listOf("codigo_profit", "cod_profit", "codigo", "sku", "cod")) ?: 0
        val idxDesc = findCol(normHeaders, listOf("descripcion", "producto", "articulo", "nombre")) ?: 1
        val idxSup = findCol(normHeaders, listOf("proveedor", "supplier", "vendedor", "empresa_prov"))
        val idxPrice = findCol(normHeaders, listOf("precio_usd", "precio", "costo_usd", "costo", "valor"))
        val idxIva = findCol(normHeaders, listOf("incluye_iva", "inc_iva", "con_iva", "iva_incluido"))
        val idxPres = findCol(normHeaders, listOf("presentacion", "udm", "unidad", "empaque"))
        val idxNotes = findCol(normHeaders, listOf("notas", "observacion", "comentarios"))

        val parsed = mutableListOf<ParsedSupplierPriceRow>()
        val warnings = mutableListOf<String>()
        var skipped = 0

        if (idxSup != null && idxPrice != null) {
            for (r in (headerIdx + 1) until rows.size) {
                val row = rows[r]
                if (row.all { it.isBlank() }) continue
                val sku = row.getOrNull(idxSku).orEmpty().trim().uppercase(Locale.ROOT).take(40)
                if (sku.equals("TOT", ignoreCase = true)) break
                val supName = row.getOrNull(idxSup).orEmpty().trim().take(120)
                val price = parseDouble(row.getOrNull(idxPrice))
                if (sku.isEmpty() || supName.length < 2 || price == null || price <= 0.0) {
                    skipped++
                    continue
                }
                parsed.add(
                    ParsedSupplierPriceRow(
                        productSku = sku,
                        productDescription = row.getOrNull(idxDesc).orEmpty().trim().take(160),
                        supplierName = supName,
                        unitPriceUsd = price,
                        includesIva = parseBoolean(idxIva?.let { row.getOrNull(it) }),
                        presentation = idxPres?.let { row.getOrNull(it) }.orEmpty().trim().ifBlank { "UND" }.uppercase(Locale.ROOT).take(40),
                        notes = idxNotes?.let { row.getOrNull(it) }.orEmpty().trim().take(160)
                    )
                )
            }
        } else {
            val supplierCols = headerRow.mapIndexedNotNull { colIdx, h ->
                val norm = normalizeKey(h)
                val isMeta = colIdx <= idxDesc || norm.isEmpty() ||
                    listOf("rubro", "categoria", "udm", "unidad", "iva", "stock", "min", "promedio", "mejor", "total", "especif").any { norm.contains(it) }
                if (!isMeta && h.trim().length >= 3) colIdx to h.trim() else null
            }
            if (supplierCols.isEmpty()) {
                warnings.add("No se encontraron columnas de proveedores ni formato estándar (Codigo_SKU, Proveedor, Precio_USD).")
            } else {
                for (r in (headerIdx + 1) until rows.size) {
                    val row = rows[r]
                    val sku = row.getOrNull(idxSku).orEmpty().trim().uppercase(Locale.ROOT).take(40)
                    if (sku.equals("TOT", ignoreCase = true)) break
                    val desc = row.getOrNull(idxDesc).orEmpty().trim().take(160)
                    if (sku.isEmpty() || desc.length < 2) {
                        skipped++
                        continue
                    }
                    val uom = idxPres?.let { row.getOrNull(it) }.orEmpty().trim().ifBlank { "UND" }.uppercase(Locale.ROOT).take(40)
                    supplierCols.forEach { (cIdx, supHeader) ->
                        val p = parseDouble(row.getOrNull(cIdx))
                        if (p != null && p > 0.0) {
                            parsed.add(
                                ParsedSupplierPriceRow(
                                    productSku = sku,
                                    productDescription = desc,
                                    supplierName = supHeader.take(120),
                                    unitPriceUsd = p,
                                    includesIva = false,
                                    presentation = uom,
                                    notes = "Importado de matriz $sheetName"
                                )
                            )
                        }
                    }
                }
            }
        }

        return ImportPreviewResult(
            entityType = ImportEntityType.SUPPLIER_PRICES,
            sheetName = sheetName,
            detectedHeaders = headerRow.filter { it.isNotBlank() }.take(12),
            supplierPrices = parsed,
            skippedRows = skipped,
            warnings = warnings
        )
    }

    private fun parseSuppliersSheet(sheetName: String, rows: List<List<String>>): ImportPreviewResult {
        val headerIdx = findHeaderRowIndex(rows, listOf("proveedor", "nombre", "razon", "rif", "corredor", "flete"))
        val headerRow = rows.getOrNull(headerIdx).orEmpty()
        val normHeaders = headerRow.map { normalizeKey(it) }

        val idxName = findCol(normHeaders, listOf("nombre", "proveedor", "razon_social", "razon", "empresa")) ?: 0
        val idxRif = findCol(normHeaders, listOf("rif", "nit", "identificacion")) ?: 1
        val idxTerms = findCol(normHeaders, listOf("condicion_pago", "condicion", "pago", "credito"))
        val idxIva = findCol(normHeaders, listOf("incluye_iva", "inc_iva", "iva"))
        val idxMin = findCol(normHeaders, listOf("minimo_delivery", "compra_minima", "minimo", "min_usd"))
        val idxMode = findCol(normHeaders, listOf("modalidad", "logistica", "entrega", "delivery"))
        val idxFreight = findCol(normHeaders, listOf("flete", "costo_flete", "envio"))
        val idxCorridor = findCol(normHeaders, listOf("corredor", "ruta", "zona", "ubicacion"))
        val idxKm = findCol(normHeaders, listOf("distancia", "km"))
        val idxMinTime = findCol(normHeaders, listOf("tiempo", "minutos", "min_viaje"))
        val idxPhone = findCol(normHeaders, listOf("telefono", "contacto", "celular", "whatsapp"))
        val idxAddress = findCol(normHeaders, listOf("direccion", "address", "domicilio"))
        val idxMaps = findCol(normHeaders, listOf("maps", "google_maps", "ubicacion_url", "enlace"))

        val parsed = mutableListOf<ParsedSupplierRow>()
        val warnings = mutableListOf<String>()
        var skipped = 0

        for (r in (headerIdx + 1) until rows.size) {
            val row = rows[r]
            if (row.all { it.isBlank() }) continue
            val name = row.getOrNull(idxName).orEmpty().trim().take(120)
            if (name.length < 2 || name.startsWith("TOTAL", ignoreCase = true)) {
                skipped++
                continue
            }
            val rawRif = row.getOrNull(idxRif).orEmpty().trim().uppercase(Locale.ROOT)
            val rif = if (rawRif.length >= 4) rawRif.take(30) else "J-000000000"
            val modeRaw = idxMode?.let { row.getOrNull(it) }.orEmpty().uppercase(Locale.ROOT)
            val mode = when {
                modeRaw.contains("DELIVERY") || modeRaw.contains("GRATIS") -> LogisticsMode.DELIVERY_GRATIS
                modeRaw.contains("FLETE") -> LogisticsMode.FLETE_FIJO
                modeRaw.contains("RETIRO") -> LogisticsMode.RETIRO_PROPIO
                (idxMin?.let { parseDouble(row.getOrNull(it)) } ?: 0.0) > 0.0 -> LogisticsMode.DELIVERY_GRATIS
                else -> LogisticsMode.RETIRO_PROPIO
            }

            parsed.add(
                ParsedSupplierRow(
                    name = name,
                    rif = rif,
                    paymentTerms = idxTerms?.let { row.getOrNull(it) }.orEmpty().trim().ifBlank { "Contado" }.take(50),
                    pricesIncludeIva = parseBoolean(idxIva?.let { row.getOrNull(it) }),
                    minOrderUsd = idxMin?.let { parseDouble(row.getOrNull(it)) }?.coerceAtLeast(0.0) ?: 0.0,
                    logisticsMode = mode,
                    fixedFreightUsd = idxFreight?.let { parseDouble(row.getOrNull(it)) }?.coerceAtLeast(0.0) ?: 0.0,
                    corridor = idxCorridor?.let { row.getOrNull(it) }.orEmpty().trim().take(80),
                    distanceKm = idxKm?.let { parseDouble(row.getOrNull(it)) }?.coerceAtLeast(0.0) ?: 0.0,
                    travelMinutes = idxMinTime?.let { parseDouble(row.getOrNull(it)) }?.toInt()?.coerceAtLeast(0) ?: 0,
                    phone = idxPhone?.let { row.getOrNull(it) }.orEmpty().trim().take(40),
                    address = idxAddress?.let { row.getOrNull(it) }.orEmpty().trim().take(250),
                    mapsUrl = idxMaps?.let { row.getOrNull(it) }.orEmpty().trim().take(350)
                )
            )
        }
        if (parsed.isEmpty()) {
            warnings.add("No se detectaron proveedores válidos en '$sheetName'.")
        }
        return ImportPreviewResult(
            entityType = ImportEntityType.SUPPLIERS,
            sheetName = sheetName,
            detectedHeaders = headerRow.filter { it.isNotBlank() }.take(12),
            suppliers = parsed,
            skippedRows = skipped,
            warnings = warnings
        )
    }

    private fun parseDotationsSheet(sheetName: String, rows: List<List<String>>): ImportPreviewResult {
        val headerIdx = findHeaderRowIndex(rows, listOf("cliente", "sede", "codigo", "sku", "cantidad", "dotacion"))
        val headerRow = rows.getOrNull(headerIdx).orEmpty()
        val normHeaders = headerRow.map { normalizeKey(it) }

        val idxClient = findCol(normHeaders, listOf("cliente_sede", "cliente", "sede", "centro_trabajo", "servicio"))
        val idxSku = findCol(normHeaders, listOf("codigo_profit", "cod_profit", "codigo", "sku", "cod"))
        val idxDesc = findCol(normHeaders, listOf("descripcion", "producto", "articulo", "insumo"))
        val idxQty = findCol(normHeaders, listOf("cantidad_mensual", "cantidad", "cant", "dotacion", "mensual"))
        val idxFreq = findCol(normHeaders, listOf("frecuencia", "periodo", "periodicidad"))

        val parsed = mutableListOf<ParsedDotationRow>()
        val warnings = mutableListOf<String>()
        var skipped = 0

        if (idxClient != null && idxSku != null && idxQty != null) {
            for (r in (headerIdx + 1) until rows.size) {
                val row = rows[r]
                if (row.all { it.isBlank() }) continue
                val clientName = row.getOrNull(idxClient).orEmpty().trim().take(120)
                val sku = row.getOrNull(idxSku).orEmpty().trim().uppercase(Locale.ROOT).take(40)
                val qty = parseDouble(row.getOrNull(idxQty))
                if (clientName.length < 2 || sku.isEmpty() || qty == null || qty <= 0.0) {
                    skipped++
                    continue
                }
                parsed.add(
                    ParsedDotationRow(
                        clientName = clientName,
                        productSku = sku,
                        productDescription = idxDesc?.let { row.getOrNull(it) }.orEmpty().trim().take(160),
                        monthlyQuantity = qty,
                        frequency = DotationFrequency.fromCode(idxFreq?.let { row.getOrNull(it) }.orEmpty())
                    )
                )
            }
        } else {
            val skuCol = idxSku ?: 0
            val descCol = idxDesc ?: 1
            val clientCols = headerRow.mapIndexedNotNull { colIdx, h ->
                val norm = normalizeKey(h)
                val isMeta = colIdx <= descCol || norm.isEmpty() ||
                    listOf("rubro", "categoria", "udm", "unidad", "total", "stock", "precio", "costo", "iva").any { norm.contains(it) }
                if (!isMeta && h.trim().length >= 2) colIdx to h.trim() else null
            }
            if (clientCols.isEmpty()) {
                warnings.add("Formato no reconocido. Usa las columnas Cliente_Sede, Codigo_SKU, Descripcion, Cantidad_Mensual, Frecuencia.")
            } else {
                for (r in (headerIdx + 1) until rows.size) {
                    val row = rows[r]
                    val sku = row.getOrNull(skuCol).orEmpty().trim().uppercase(Locale.ROOT).take(40)
                    if (sku.isEmpty() || sku.equals("TOT", ignoreCase = true) || sku.startsWith("TOTAL", ignoreCase = true)) continue
                    val desc = row.getOrNull(descCol).orEmpty().trim().take(160)
                    clientCols.forEach { (cIdx, clientHeader) ->
                        val qty = parseDouble(row.getOrNull(cIdx))
                        if (qty != null && qty > 0.0) {
                            parsed.add(
                                ParsedDotationRow(
                                    clientName = clientHeader.take(120),
                                    productSku = sku,
                                    productDescription = desc,
                                    monthlyQuantity = qty,
                                    frequency = DotationFrequency.MENSUAL
                                )
                            )
                        }
                    }
                }
            }
        }

        return ImportPreviewResult(
            entityType = ImportEntityType.CLIENT_DOTATIONS,
            sheetName = sheetName,
            detectedHeaders = headerRow.filter { it.isNotBlank() }.take(12),
            dotations = parsed,
            skippedRows = skipped,
            warnings = warnings
        )
    }

    private fun parseWorkersSheet(sheetName: String, rows: List<List<String>>): ImportPreviewResult {
        val headerIdx = findHeaderRowIndex(rows, listOf("cedula", "nombre", "cargo", "centro", "empresa", "estado"))
        val headerRow = rows.getOrNull(headerIdx).orEmpty()
        val normHeaders = headerRow.map { normalizeKey(it) }

        val idxCedula = findCol(normHeaders, listOf("cedula", "ci", "c_i", "documento", "identidad")) ?: 0
        val idxName = findCol(normHeaders, listOf("nombre_completo", "nombre", "trabajador", "apellidos_y_nombres", "empleado")) ?: 1
        val idxRole = findCol(normHeaders, listOf("cargo", "puesto", "funcion", "rol"))
        val idxCenter = findCol(normHeaders, listOf("centro_de_trabajo", "centro_trabajo", "centro", "sede", "ubicacion", "servicio"))
        val idxCompany = findCol(normHeaders, listOf("empresa", "compania", "nomina"))
        val idxStatus = findCol(normHeaders, listOf("estado", "estatus", "status", "situacion"))
        val idxHire = findCol(normHeaders, listOf("fecha_de_ingreso", "fecha_ingreso", "ingreso"))
        val idxExit = findCol(normHeaders, listOf("fecha_de_retiro", "fecha_retiro", "retiro", "egreso"))
        val idxShirt = findCol(normHeaders, listOf("talla_camisa", "camisa", "chemise", "franel"))
        val idxPants = findCol(normHeaders, listOf("talla_pantalon", "pantalon", "jeans"))
        val idxBoot = findCol(normHeaders, listOf("talla_botas", "talla_calzado", "botas", "calzado", "zapatos"))

        val parsed = mutableListOf<ParsedWorkerRow>()
        val warnings = mutableListOf<String>()
        var skipped = 0

        for (r in (headerIdx + 1) until rows.size) {
            val row = rows[r]
            if (row.all { it.isBlank() }) continue
            val rawCedula = row.getOrNull(idxCedula).orEmpty().trim()
            val fullName = row.getOrNull(idxName).orEmpty().trim().take(120)
            if (rawCedula.length < 4 || fullName.length < 2 || rawCedula.startsWith("TOTAL", ignoreCase = true)) {
                skipped++
                continue
            }
            val cleanCedula = if (rawCedula.first().isDigit()) "V-$rawCedula" else rawCedula.uppercase(Locale.ROOT)
            parsed.add(
                ParsedWorkerRow(
                    cedula = cleanCedula.take(30),
                    fullName = fullName,
                    role = idxRole?.let { row.getOrNull(it) }.orEmpty().trim().ifBlank { "Operario" }.take(100),
                    workCenter = idxCenter?.let { row.getOrNull(it) }.orEmpty().trim().ifBlank { "SEDE CENTRAL" }.take(120),
                    companyName = idxCompany?.let { row.getOrNull(it) }.orEmpty().trim().ifBlank { "EMPRESA PRINCIPAL" }.take(120),
                    status = WorkerStatus.fromCode(idxStatus?.let { row.getOrNull(it) }.orEmpty()),
                    hireDate = idxHire?.let { row.getOrNull(it) }.orEmpty().trim().take(30),
                    exitDate = idxExit?.let { row.getOrNull(it) }.orEmpty().trim().take(30),
                    shirtSize = idxShirt?.let { row.getOrNull(it) }.orEmpty().trim().ifBlank { "M" }.uppercase(Locale.ROOT).take(12),
                    pantsSize = idxPants?.let { row.getOrNull(it) }.orEmpty().trim().ifBlank { "32" }.uppercase(Locale.ROOT).take(12),
                    bootSize = idxBoot?.let { row.getOrNull(it) }.orEmpty().trim().ifBlank { "40" }.uppercase(Locale.ROOT).take(12)
                )
            )
        }
        if (parsed.isEmpty()) {
            warnings.add("No se detectaron trabajadores válidos. Verifica las columnas Cedula y Nombre_Completo.")
        }
        return ImportPreviewResult(
            entityType = ImportEntityType.WORKERS,
            sheetName = sheetName,
            detectedHeaders = headerRow.filter { it.isNotBlank() }.take(12),
            workers = parsed,
            skippedRows = skipped,
            warnings = warnings
        )
    }

    private fun parseMachinerySheet(sheetName: String, rows: List<List<String>>): ImportPreviewResult {
        val headerIdx = findHeaderRowIndex(rows, listOf("nuevo_codigo", "codigo", "servicio", "descripcion", "ubicacion", "modelo", "estado"))
        val headerRow = rows.getOrNull(headerIdx).orEmpty()
        val normHeaders = headerRow.map { normalizeKey(it) }

        val idxCode = findCol(normHeaders, listOf("nuevo_codigo", "codigo_nuevo", "codigo", "cod_equipo", "activo")) ?: 0
        val idxPrev = findCol(normHeaders, listOf("codigo_anterior", "cod_anterior", "anterior"))
        val idxCat = findCol(normHeaders, listOf("servicio", "categoria", "tipo", "equipo", "rubro"))
        val idxDesc = findCol(normHeaders, listOf("descripcion", "nombre", "detalle", "maquinaria")) ?: 1
        val idxModel = findCol(normHeaders, listOf("modelo", "marca", "marca_modelo", "serial"))
        val idxQty = findCol(normHeaders, listOf("cantidad", "cant", "unidades"))
        val idxLoc = findCol(normHeaders, listOf("ubicacion", "sede", "cliente", "centro", "almacen"))
        val idxStatus = findCol(normHeaders, listOf("estado", "estatus", "condicion", "operatividad"))
        val idxObs = findCol(normHeaders, listOf("observaciones", "observacion", "notas", "comentarios"))

        val parsed = mutableListOf<ParsedMachineryRow>()
        val warnings = mutableListOf<String>()
        var skipped = 0

        for (r in (headerIdx + 1) until rows.size) {
            val row = rows[r]
            if (row.all { it.isBlank() }) continue
            val code = row.getOrNull(idxCode).orEmpty().trim().uppercase(Locale.ROOT).take(40)
            val desc = row.getOrNull(idxDesc).orEmpty().trim().take(160)
            if (code.length < 2 || desc.length < 2 || code.startsWith("TOTAL", ignoreCase = true)) {
                skipped++
                continue
            }
            val obs = idxObs?.let { row.getOrNull(it) }.orEmpty().trim().take(300)
            val statusRaw = idxStatus?.let { row.getOrNull(it) }.orEmpty().ifBlank { obs }
            parsed.add(
                ParsedMachineryRow(
                    code = code,
                    previousCode = idxPrev?.let { row.getOrNull(it) }.orEmpty().trim().uppercase(Locale.ROOT).take(40),
                    category = idxCat?.let { row.getOrNull(it) }.orEmpty().trim().ifBlank { "MAQUINARIA" }.uppercase(Locale.ROOT).take(80),
                    description = desc,
                    model = idxModel?.let { row.getOrNull(it) }.orEmpty().trim().take(80),
                    quantity = idxQty?.let { parseDouble(row.getOrNull(it)) }?.coerceAtLeast(1.0) ?: 1.0,
                    currentLocation = idxLoc?.let { row.getOrNull(it) }.orEmpty().trim().ifBlank { "ALMACEN PRINCIPAL" }.take(120),
                    status = MachineryStatus.fromCode(statusRaw),
                    observations = obs
                )
            )
        }
        if (parsed.isEmpty()) {
            warnings.add("No se detectaron equipos válidos. Verifica las columnas NUEVO CODIGO y DESCRIPCION.")
        }
        return ImportPreviewResult(
            entityType = ImportEntityType.MACHINERY,
            sheetName = sheetName,
            detectedHeaders = headerRow.filter { it.isNotBlank() }.take(12),
            machinery = parsed,
            skippedRows = skipped,
            warnings = warnings
        )
    }

    private fun parseXlsxBytes(fileName: String, bytes: ByteArray): ParsedSpreadsheet {
        val entries = mutableMapOf<String, ByteArray>()
        ZipInputStream(ByteArrayInputStream(bytes)).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                val entryName = entry.name
                val isRelevant = entryName == "xl/sharedStrings.xml" ||
                    entryName == "xl/workbook.xml" ||
                    entryName == "xl/_rels/workbook.xml.rels" ||
                    (entryName.startsWith("xl/worksheets/") && entryName.endsWith(".xml"))
                if (!entry.isDirectory && isRelevant) {
                    entries[entryName] = zis.readBytes()
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }

        val sharedStrings = entries["xl/sharedStrings.xml"]?.let { parseSharedStrings(ByteArrayInputStream(it)) }
            ?: emptyList()
        val relTargets = entries["xl/_rels/workbook.xml.rels"]?.let { parseWorkbookRels(ByteArrayInputStream(it)) }
            ?: emptyMap()
        val sheetInfos = entries["xl/workbook.xml"]?.let { parseWorkbookSheets(ByteArrayInputStream(it)) }
            ?: emptyList()

        val sheets = linkedMapOf<String, List<List<String>>>()
        if (sheetInfos.isNotEmpty()) {
            for ((name, relId) in sheetInfos) {
                val rawTarget = relTargets[relId].orEmpty().removePrefix("/")
                val fullPath = if (rawTarget.startsWith("xl/")) rawTarget else "xl/$rawTarget"
                val xmlBytes = entries[fullPath] ?: continue
                sheets[name] = parseWorksheet(ByteArrayInputStream(xmlBytes), sharedStrings)
            }
        } else {
            entries.filterKeys { it.startsWith("xl/worksheets/") && it.endsWith(".xml") }
                .toSortedMap()
                .forEach { (path, xmlBytes) ->
                    val label = path.substringAfterLast('/').removeSuffix(".xml")
                    sheets[label] = parseWorksheet(ByteArrayInputStream(xmlBytes), sharedStrings)
                }
        }

        require(sheets.isNotEmpty()) { "El archivo Excel no contiene hojas válidas (.xlsx/.xlsm)." }
        return ParsedSpreadsheet(fileName = fileName, sheets = sheets)
    }

    private fun parseSharedStrings(stream: InputStream): List<String> {
        val result = mutableListOf<String>()
        val parser = Xml.newPullParser()
        parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
        parser.setInput(stream, "UTF-8")

        var inSi = false
        val current = StringBuilder()
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> {
                    when (parser.name) {
                        "si" -> {
                            inSi = true
                            current.clear()
                        }
                        "t" -> if (inSi) {
                            current.append(parser.nextText())
                        }
                    }
                }
                XmlPullParser.END_TAG -> {
                    if (parser.name == "si" && inSi) {
                        result.add(current.toString())
                        inSi = false
                    }
                }
            }
            event = parser.next()
        }
        return result
    }

    private fun parseWorkbookRels(stream: InputStream): Map<String, String> {
        val map = mutableMapOf<String, String>()
        val parser = Xml.newPullParser()
        parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
        parser.setInput(stream, "UTF-8")
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            if (event == XmlPullParser.START_TAG && parser.name.endsWith("Relationship")) {
                val id = parser.getAttributeValue(null, "Id")
                val target = parser.getAttributeValue(null, "Target")
                if (!id.isNullOrBlank() && !target.isNullOrBlank()) {
                    map[id] = target
                }
            }
            event = parser.next()
        }
        return map
    }

    private fun parseWorkbookSheets(stream: InputStream): List<Pair<String, String>> {
        val list = mutableListOf<Pair<String, String>>()
        val parser = Xml.newPullParser()
        parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
        parser.setInput(stream, "UTF-8")
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            if (event == XmlPullParser.START_TAG && parser.name == "sheet") {
                val name = parser.getAttributeValue(null, "name")
                val relId = parser.getAttributeValue(null, "r:id")
                    ?: parser.getAttributeValue(null, "id")
                if (!name.isNullOrBlank() && !relId.isNullOrBlank()) {
                    list.add(name to relId)
                }
            }
            event = parser.next()
        }
        return list
    }

    private fun parseWorksheet(stream: InputStream, sharedStrings: List<String>): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        val parser = Xml.newPullParser()
        parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
        parser.setInput(stream, "UTF-8")

        var currentRow = mutableListOf<String>()
        var cellType = ""
        var cellColIdx = -1
        var event = parser.eventType

        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> {
                    when (parser.name) {
                        "row" -> currentRow = mutableListOf()
                        "c" -> {
                            cellType = parser.getAttributeValue(null, "t").orEmpty()
                            val ref = parser.getAttributeValue(null, "r").orEmpty()
                            cellColIdx = if (ref.isNotBlank()) columnRefToIndex(ref) else currentRow.size
                        }
                        "v" -> {
                            val raw = parser.nextText()
                            val value = if (cellType == "s") {
                                raw.toIntOrNull()?.let { sharedStrings.getOrNull(it) }.orEmpty()
                            } else {
                                raw
                            }
                            if (cellColIdx >= 0 && cellColIdx < 200) {
                                while (currentRow.size <= cellColIdx) currentRow.add("")
                                currentRow[cellColIdx] = value.trim()
                            }
                        }
                        "t" -> {
                            if (cellType == "inlineStr") {
                                val value = parser.nextText()
                                if (cellColIdx >= 0 && cellColIdx < 200) {
                                    while (currentRow.size <= cellColIdx) currentRow.add("")
                                    currentRow[cellColIdx] = value.trim()
                                }
                            }
                        }
                    }
                }
                XmlPullParser.END_TAG -> {
                    if (parser.name == "row") {
                        if (currentRow.any { it.isNotBlank() }) {
                            rows.add(currentRow)
                        }
                        if (rows.size >= 4000) break
                    }
                }
            }
            event = parser.next()
        }
        return rows
    }

    private fun columnRefToIndex(cellRef: String): Int {
        var idx = 0
        for (ch in cellRef) {
            if (ch in 'A'..'Z') {
                idx = idx * 26 + (ch - 'A' + 1)
            } else if (ch in 'a'..'z') {
                idx = idx * 26 + (ch - 'a' + 1)
            } else {
                break
            }
        }
        return (idx - 1).coerceAtLeast(0)
    }

    private fun decodeTextBytes(bytes: ByteArray): String {
        val utf8 = bytes.toString(Charsets.UTF_8).removePrefix("\uFEFF")
        return if (utf8.contains('\uFFFD')) bytes.toString(Charsets.ISO_8859_1) else utf8
    }

    private fun parseDelimitedText(text: String): List<List<String>> {
        val lines = text.lines().filter { it.isNotBlank() && !it.trim().startsWith("===") }
        if (lines.isEmpty()) return emptyList()
        val sample = lines.take(6).joinToString("\n")
        val counts = listOf(
            '\t' to sample.count { it == '\t' },
            ';' to sample.count { it == ';' },
            '|' to sample.count { it == '|' },
            ',' to sample.count { it == ',' }
        )
        val delimiter = counts.maxByOrNull { it.second }?.takeIf { it.second > 0 }?.first ?: ','
        return lines.map { splitCsvLine(it, delimiter) }
    }

    private fun parseJsonText(text: String): List<List<String>> {
        return runCatching {
            val trimmed = text.trim()
            val arr = when {
                trimmed.startsWith("[") -> org.json.JSONArray(trimmed)
                trimmed.startsWith("{") -> {
                    val obj = org.json.JSONObject(trimmed)
                    obj.optJSONArray("records") ?: obj.optJSONArray("data") ?: obj.optJSONArray("items") ?: org.json.JSONArray()
                }
                else -> org.json.JSONArray()
            }
            if (arr.length() == 0) return emptyList()
            val headerSet = linkedSetOf<String>()
            for (i in 0 until arr.length()) {
                val item = arr.optJSONObject(i) ?: continue
                val keys = item.keys()
                while (keys.hasNext()) headerSet.add(keys.next())
            }
            val headers = headerSet.toList()
            val out = mutableListOf<List<String>>()
            out.add(headers)
            for (i in 0 until arr.length()) {
                val item = arr.optJSONObject(i) ?: continue
                out.add(headers.map { k -> item.opt(k)?.toString()?.takeIf { it != "null" }.orEmpty() })
            }
            out
        }.getOrDefault(emptyList())
    }

    private fun parseExcelXmlText(text: String): LinkedHashMap<String, List<List<String>>> {
        val sheets = linkedMapOf<String, List<List<String>>>()
        runCatching {
            val parser = Xml.newPullParser()
            parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
            parser.setInput(ByteArrayInputStream(text.toByteArray(Charsets.UTF_8)), "UTF-8")
            var currentSheet = "Hoja1"
            var currentRows = mutableListOf<List<String>>()
            var currentRow = mutableListOf<String>()
            var event = parser.eventType
            while (event != XmlPullParser.END_DOCUMENT) {
                when (event) {
                    XmlPullParser.START_TAG -> {
                        val tag = parser.name.substringAfter(':')
                        when {
                            tag.equals("Worksheet", ignoreCase = true) -> {
                                currentSheet = parser.getAttributeValue(null, "ss:Name")
                                    ?: parser.getAttributeValue(null, "Name") ?: "Hoja${sheets.size + 1}"
                                currentRows = mutableListOf()
                            }
                            tag.equals("Row", ignoreCase = true) -> currentRow = mutableListOf()
                            tag.equals("Data", ignoreCase = true) -> currentRow.add(parser.nextText().trim())
                        }
                    }
                    XmlPullParser.END_TAG -> {
                        val tag = parser.name.substringAfter(':')
                        when {
                            tag.equals("Row", ignoreCase = true) -> {
                                if (currentRow.any { it.isNotBlank() }) currentRows.add(currentRow)
                            }
                            tag.equals("Worksheet", ignoreCase = true) -> {
                                if (currentRows.isNotEmpty()) sheets[currentSheet] = currentRows
                            }
                        }
                    }
                }
                event = parser.next()
            }
        }
        return sheets
    }

    private fun splitCsvLine(line: String, delimiter: Char): List<String> {
        val result = mutableListOf<String>()
        val sb = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < line.length) {
            val c = line[i]
            when {
                c == '"' -> {
                    if (inQuotes && i + 1 < line.length && line[i + 1] == '"') {
                        sb.append('"')
                        i++
                    } else {
                        inQuotes = !inQuotes
                    }
                }
                c == delimiter && !inQuotes -> {
                    result.add(sb.toString().trim())
                    sb.clear()
                }
                else -> sb.append(c)
            }
            i++
        }
        result.add(sb.toString().trim())
        return result
    }

    private fun findHeaderRowIndex(rows: List<List<String>>, keywords: List<String>): Int {
        var bestIdx = 0
        var bestScore = -1
        val limit = minOf(rows.size, 20)
        for (i in 0 until limit) {
            val score = rows[i].sumOf { cell ->
                val n = normalizeKey(cell)
                if (keywords.any { kw -> n.contains(kw) }) 1 else 0
            }
            if (score > bestScore) {
                bestScore = score
                bestIdx = i
            }
        }
        return if (bestScore > 0) bestIdx else 0
    }

    private fun findCol(normHeaders: List<String>, candidates: List<String>): Int? {
        for (cand in candidates) {
            val exact = normHeaders.indexOfFirst { it == cand }
            if (exact >= 0) return exact
        }
        for (cand in candidates) {
            val partial = normHeaders.indexOfFirst { it.contains(cand) }
            if (partial >= 0) return partial
        }
        return null
    }

    private fun normalizeKey(raw: String): String {
        val noAccents = Normalizer.normalize(raw, Normalizer.Form.NFD)
            .replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
        return noAccents.lowercase(Locale.ROOT)
            .replace(Regex("[^a-z0-9]+"), "_")
            .trim('_')
    }

    private fun parseDouble(raw: String?): Double? {
        if (raw.isNullOrBlank()) return null
        val cleaned = raw.trim()
            .replace("$", "")
            .replace("USD", "", ignoreCase = true)
            .replace("Bs", "", ignoreCase = true)
            .replace(" ", "")
        val normalized = if (cleaned.contains(',') && cleaned.contains('.')) {
            if (cleaned.lastIndexOf(',') > cleaned.lastIndexOf('.')) {
                cleaned.replace(".", "").replace(',', '.')
            } else {
                cleaned.replace(",", "")
            }
        } else if (cleaned.contains(',')) {
            cleaned.replace(',', '.')
        } else {
            cleaned
        }
        return normalized.toDoubleOrNull()
    }

    private fun parseBoolean(raw: String?): Boolean {
        val v = raw.orEmpty().trim().lowercase(Locale.ROOT)
        return v in setOf("si", "sí", "s", "true", "1", "yes", "x", "con iva")
    }

    private fun queryDisplayName(context: Context, uri: Uri): String? {
        return try {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) cursor.getString(0) else null
                }
        } catch (_: Exception) {
            uri.lastPathSegment
        }
    }
}
