package com.kalpe.app.data.exporter

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import com.kalpe.app.data.model.ClientSite
import com.kalpe.app.data.model.Company
import com.kalpe.app.data.model.EppRecord
import com.kalpe.app.data.model.PdfTextOverrides
import com.kalpe.app.data.model.Product
import com.kalpe.app.data.model.Supplier
import com.kalpe.app.data.model.SupplierPriceEntry
import com.kalpe.app.data.model.Worker
import com.kalpe.app.data.pdf.DepartmentPdfGenerator
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class ExportFormat(
    val ext: String,
    val mimeType: String,
    val label: String,
    val description: String
) {
    EXCEL("xls", "application/vnd.ms-excel", "Excel (.xls)", "Hoja de cálculo con formato de tabla"),
    CSV("csv", "text/csv", "CSV (.csv)", "Compatible con Excel, Sheets y sistemas ERP"),
    PDF("pdf", "application/pdf", "PDF (.pdf)", "Documento listo para imprimir o enviar"),
    TXT("txt", "text/plain", "Texto (.txt)", "Archivo plano tabulado ligero"),
    JSON("json", "application/json", "JSON (.json)", "Respaldo estructurado para integraciones")
}

object UniversalExporter {

    fun buildExportBytes(
        format: ExportFormat,
        title: String,
        subtitle: String,
        company: Company?,
        headers: List<String>,
        rows: List<List<String>>,
        context: Context? = null,
        pdfOverrides: PdfTextOverrides? = null
    ): ByteArray = when (format) {
        ExportFormat.EXCEL -> buildExcelXml(title, headers, rows).toByteArray(Charsets.UTF_8)
        ExportFormat.CSV -> buildCsv(headers, rows).toByteArray(Charsets.UTF_8)
        ExportFormat.TXT -> buildTxt(title, headers, rows).toByteArray(Charsets.UTF_8)
        ExportFormat.JSON -> buildJson(title, headers, rows).toByteArray(Charsets.UTF_8)
        ExportFormat.PDF -> DepartmentPdfGenerator.buildGenericTablePdf(
            title = title,
            subtitle = subtitle,
            company = company,
            headers = headers,
            rows = rows,
            context = context,
            overrides = pdfOverrides
        )
    }

    fun productsTable(products: List<Product>): Pair<List<String>, List<List<String>>> {
        val headers = listOf("SKU", "Descripción", "Rubro", "UDM", "Stock", "Mínimo", "Costo USD", "IVA %")
        val rows = products.map { p ->
            listOf(
                p.sku, p.description, p.category, p.uom,
                String.format(Locale.US, "%.2f", p.currentStock),
                String.format(Locale.US, "%.2f", p.minStock),
                String.format(Locale.US, "%.2f", p.averageCostUsd),
                "${p.ivaPercent}"
            )
        }
        return headers to rows
    }

    fun supplierPricesTable(prices: List<SupplierPriceEntry>): Pair<List<String>, List<List<String>>> {
        val headers = listOf("SKU", "Descripción", "Proveedor", "Precio USD", "Incluye IVA", "Presentación", "Notas")
        val rows = prices.map { sp ->
            listOf(
                sp.productSku, sp.productDescription, sp.supplierName,
                String.format(Locale.US, "%.2f", sp.unitPriceUsd),
                if (sp.includesIva) "SI" else "NO",
                sp.presentation, sp.notes
            )
        }
        return headers to rows
    }

    fun suppliersTable(suppliers: List<Supplier>): Pair<List<String>, List<List<String>>> {
        val headers = listOf(
            "Proveedor", "RIF", "Categoría", "Pago", "Encargado Principal",
            "Encargados", "Teléfono", "WhatsApp", "Correos",
            "Logística", "Mínimo USD", "Corredor", "Dirección", "Maps"
        )
        val rows = suppliers.map { s ->
            val contactsText = s.parsedContacts().joinToString(" | ") { c ->
                listOf(c.name, c.role, c.phone, c.email).filter { it.isNotBlank() }.joinToString(" - ")
            }
            listOf(
                s.name, s.rif, s.category, s.paymentTerms, s.primaryContactName(),
                contactsText, s.primaryPhone(), s.whatsapp.ifBlank { s.primaryPhone() },
                s.allEmails().joinToString(", "),
                s.logisticsEnum().label,
                String.format(Locale.US, "%.2f", s.minOrderUsd),
                s.corridor, s.address, s.mapsUrl
            )
        }
        return headers to rows
    }

    fun clientsTable(clients: List<ClientSite>): Pair<List<String>, List<List<String>>> {
        val headers = listOf(
            "Cliente / Sede", "Razón Social", "RIF", "Estado", "Condición Pago",
            "Encargado Principal", "Encargados", "Teléfono", "Correos Corporativos",
            "Dirección", "Dirección Fiscal", "Maps", "Dotación"
        )
        val rows = clients.map { c ->
            val contactsText = c.parsedContacts().joinToString(" | ") { ct ->
                listOf(ct.name, ct.role, ct.phone, ct.email).filter { it.isNotBlank() }.joinToString(" - ")
            }
            listOf(
                c.name, c.legalName, c.rif,
                if (c.active) "Activo" else "Inactivo",
                c.paymentTerms, c.primaryContactName(), contactsText,
                c.primaryPhone(), c.allCorporateEmails().joinToString(", "),
                c.address, c.fiscalAddress, c.mapsUrl, c.dotationSummary
            )
        }
        return headers to rows
    }

    fun companiesTable(companies: List<Company>): Pair<List<String>, List<List<String>>> {
        val headers = listOf("Razón Social", "Nombre Corto", "RIF", "Agente Ret.", "% Ret.", "Almacén", "Pref. OC", "Pref. NE", "Dirección Fiscal")
        val rows = companies.map { c ->
            listOf(
                c.name, c.shortName, c.rif,
                if (c.withholdingAgent) "SI" else "NO",
                "${c.withholdingPercent}%",
                c.warehouseName, c.prefixOc, c.prefixNe, c.fiscalAddress
            )
        }
        return headers to rows
    }

    fun eppRecordsTable(records: List<EppRecord>): Pair<List<String>, List<List<String>>> {
        val headers = listOf("Control", "Tipo", "Fecha", "Cédula", "Trabajador", "Sede", "Código", "Artículo", "Talla", "Cant.", "Motivo")
        val rows = records.map { r ->
            listOf(
                r.controlNumber, r.typeEnum().label, r.effectiveDateIso(),
                r.workerCedula, r.workerName, r.workCenter,
                r.itemCode, r.itemDescription, r.size,
                String.format(Locale.US, "%.0f", r.quantity), r.reason
            )
        }
        return headers to rows
    }

    fun workersTable(workers: List<Worker>): Pair<List<String>, List<List<String>>> {
        val headers = listOf("Cédula", "Nombre Completo", "Cargo", "Centro de Trabajo", "Empresa", "Estado", "Ingreso", "Retiro", "Camisa", "Pantalón", "Botas")
        val rows = workers.map { w ->
            listOf(
                w.cedula, w.fullName, w.role, w.workCenter, w.companyName,
                w.statusEnum().label, w.hireDate, w.exitDate,
                w.shirtSize, w.pantsSize, w.bootSize
            )
        }
        return headers to rows
    }

    fun shareBytes(
        context: Context,
        bytes: ByteArray,
        fileBaseName: String,
        format: ExportFormat,
        chooserTitle: String = "Compartir archivo"
    ) {
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        val safeBase = fileBaseName.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(50)
        val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
        val file = File(dir, "${safeBase}_${stamp}.${format.ext}")
        file.writeBytes(bytes)
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = format.mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(intent, chooserTitle).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
    }

    private fun buildCsv(headers: List<String>, rows: List<List<String>>): String = buildString {
        append("\uFEFF") // UTF-8 BOM for clean Spanish accents in Excel
        appendLine(headers.joinToString(",") { csvCell(it) })
        rows.forEach { row ->
            appendLine(headers.indices.joinToString(",") { i -> csvCell(row.getOrNull(i).orEmpty()) })
        }
    }

    private fun csvCell(raw: String): String {
        val clean = raw.replace("\r", " ").replace("\n", " ")
        return if (clean.contains(',') || clean.contains('"') || clean.contains(';')) {
            "\"${clean.replace("\"", "\"\"")}\""
        } else {
            clean
        }
    }

    private fun buildTxt(title: String, headers: List<String>, rows: List<List<String>>): String = buildString {
        appendLine(title)
        appendLine("=".repeat(title.length.coerceIn(16, 80)))
        appendLine(headers.joinToString("\t"))
        rows.forEach { row ->
            appendLine(headers.indices.joinToString("\t") { i ->
                row.getOrNull(i).orEmpty().replace("\t", " ").replace("\n", " ")
            })
        }
    }

    private fun buildJson(title: String, headers: List<String>, rows: List<List<String>>): String {
        val root = JSONObject()
        root.put("title", title)
        root.put("exportedAt", SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date()))
        root.put("count", rows.size)
        val arr = JSONArray()
        rows.forEach { row ->
            val obj = JSONObject()
            headers.forEachIndexed { idx, h ->
                obj.put(h, row.getOrNull(idx).orEmpty())
            }
            arr.put(obj)
        }
        root.put("records", arr)
        return root.toString(2)
    }

    private fun buildExcelXml(sheetTitle: String, headers: List<String>, rows: List<List<String>>): String {
        fun esc(s: String) = s
            .replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
        val safeSheet = sheetTitle.replace(Regex("[\\\\/:*?\\[\\]]"), " ").trim().take(31).ifBlank { "Datos" }
        return buildString {
            appendLine("""<?xml version="1.0" encoding="UTF-8"?>""")
            appendLine("""<?mso-application progid="Excel.Sheet"?>""")
            appendLine("""<Workbook xmlns="urn:schemas-microsoft-com:office:spreadsheet" xmlns:ss="urn:schemas-microsoft-com:office:spreadsheet">""")
            appendLine("""  <Styles><Style ss:ID="Header"><Font ss:Bold="1" ss:Color="#FFFFFF"/><Interior ss:Color="#1B365D" ss:Pattern="Solid"/></Style></Styles>""")
            appendLine("""  <Worksheet ss:Name="${esc(safeSheet)}"><Table>""")
            append("    <Row>")
            headers.forEach { h ->
                append("""<Cell ss:StyleID="Header"><Data ss:Type="String">${esc(h)}</Data></Cell>""")
            }
            appendLine("</Row>")
            rows.forEach { row ->
                append("    <Row>")
                headers.indices.forEach { idx ->
                    val cell = row.getOrNull(idx).orEmpty()
                    val num = cell.toDoubleOrNull()
                    if (num != null && !cell.startsWith("0") && !cell.contains('-')) {
                        append("""<Cell><Data ss:Type="Number">$num</Data></Cell>""")
                    } else {
                        append("""<Cell><Data ss:Type="String">${esc(cell)}</Data></Cell>""")
                    }
                }
                appendLine("</Row>")
            }
            appendLine("  </Table></Worksheet>")
            appendLine("</Workbook>")
        }
    }
}
