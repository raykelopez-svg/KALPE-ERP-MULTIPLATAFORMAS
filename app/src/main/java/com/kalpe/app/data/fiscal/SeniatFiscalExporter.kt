package com.kalpe.app.data.fiscal

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import com.kalpe.app.data.model.Company
import com.kalpe.app.data.model.VendorInvoice
import java.io.File
import java.nio.charset.StandardCharsets
import java.util.Locale

/**
 * Generates Venezuelan SENIAT VAT Withholding TXT (16 tab-delimited columns, Providencia 0049)
 * and Excel/Profit Plus compatible Purchase Book CSV.
 */
object SeniatFiscalExporter {

    private fun cleanRif(raw: String): String =
        raw.trim().uppercase(Locale.ROOT).replace("-", "").replace(" ", "").ifBlank { "J000000000" }

    private fun fmtDec(value: Double): String = String.format(Locale.US, "%.2f", value)

    fun buildSeniatIvaTxt(
        company: Company,
        invoices: List<VendorInvoice>,
        periodYyyyMm: String? = null
    ): Pair<Int, ByteArray> {
        val cleanPeriodFilter = periodYyyyMm?.trim()?.replace("-", "")?.take(6).orEmpty()
        val eligible = invoices.filter { inv ->
            inv.hasSeniatWithholding() && (
                cleanPeriodFilter.isBlank() ||
                    inv.issueDate.replace("-", "").startsWith(cleanPeriodFilter)
                )
        }

        val agentRif = cleanRif(company.rif)
        val sb = StringBuilder()

        eligible.forEach { inv ->
            val period = inv.issueDate.replace("-", "").take(6).takeIf { it.length == 6 } ?: "202612"
            val issueDate = inv.issueDate.take(10).ifBlank { "2026-12-15" }
            val supplierRif = cleanRif(inv.supplierRif)
            val invoiceNo = inv.invoiceNumber.trim().replace("\t", " ")
            val controlNo = inv.controlNumber.trim().ifBlank { "00-0000000" }.replace("\t", " ")
            val rate = inv.bcvRate.coerceAtLeast(1.0)
            val totalBs = inv.grossInvoiceUsd() * rate
            val baseBs = inv.subtotalUsd * rate
            val retainedBs = inv.withholdingUsd * rate
            val exemptBs = if (inv.ivaUsd <= 0.0) inv.subtotalUsd * rate else 0.0
            val voucherNo = inv.withholdingVoucherNo.trim().ifBlank { "${period}00000001" }
            val aliquot = if (inv.ivaUsd > 0.0) "16.00" else "0.00"

            // Official 16 SENIAT columns separated by TAB:
            // 1.RIF Agente 2.Periodo 3.Fecha Fac 4.Tipo Op (C=Compra) 5.Tipo Doc (01=Factura)
            // 6.RIF Sujeto 7.Num Fac 8.Num Control 9.Monto Total Bs 10.Base Imp Bs
            // 11.IVA Retenido Bs 12.Num Doc Afectado 13.Num Comprobante 14.Monto Exento Bs
            // 15.Alicuota 16.Num Expediente
            sb.append(
                listOf(
                    agentRif,
                    period,
                    issueDate,
                    "C",
                    "01",
                    supplierRif,
                    invoiceNo,
                    controlNo,
                    fmtDec(totalBs),
                    fmtDec(baseBs),
                    fmtDec(retainedBs),
                    "0",
                    voucherNo,
                    fmtDec(exemptBs),
                    aliquot,
                    "0"
                ).joinToString("\t")
            )
            sb.append("\r\n")
        }

        return eligible.size to sb.toString().toByteArray(StandardCharsets.UTF_8)
    }

    fun buildPurchaseBookCsv(
        company: Company,
        invoices: List<VendorInvoice>,
        periodYyyyMm: String? = null
    ): Pair<Int, ByteArray> {
        val cleanPeriodFilter = periodYyyyMm?.trim()?.replace("-", "")?.take(6).orEmpty()
        val eligible = invoices.filter { inv ->
            cleanPeriodFilter.isBlank() || inv.issueDate.replace("-", "").startsWith(cleanPeriodFilter)
        }

        val sb = StringBuilder()
        sb.append('\uFEFF') // UTF-8 BOM for Microsoft Excel
        sb.appendLine(
            "Empresa,RIF_Empresa,Fecha_Emision,Vencimiento,Proveedor,RIF_Proveedor,Num_Factura,Num_Control,Ref_OC,Tasa_BCV,Base_USD,IVA_16_USD,Porc_Retencion,Retencion_IVA_USD,Comprobante_SENIAT,Neto_Pagar_USD,Pagado_USD,Saldo_Pendiente_USD,Base_Bs,IVA_Bs,Retencion_Bs,Neto_Pagar_Bs,Estado,Ultima_Referencia"
        )

        fun csvEsc(raw: String): String {
            val clean = raw.replace("\"", "\"\"").replace("\n", " ").replace("\r", " ")
            return "\"$clean\""
        }

        eligible.forEach { inv ->
            val rate = inv.bcvRate.coerceAtLeast(1.0)
            val cols = listOf(
                csvEsc(company.shortName),
                csvEsc(company.rif),
                csvEsc(inv.issueDate),
                csvEsc(inv.dueDate),
                csvEsc(inv.supplierName),
                csvEsc(inv.supplierRif),
                csvEsc(inv.invoiceNumber),
                csvEsc(inv.controlNumber),
                csvEsc(inv.purchaseRequestCode),
                fmtDec(rate),
                fmtDec(inv.subtotalUsd),
                fmtDec(inv.ivaUsd),
                inv.withholdingPercent.toString(),
                fmtDec(inv.withholdingUsd),
                csvEsc(inv.withholdingVoucherNo),
                fmtDec(inv.netPayableUsd),
                fmtDec(inv.paidUsd),
                fmtDec(inv.remainingUsd()),
                fmtDec(inv.subtotalUsd * rate),
                fmtDec(inv.ivaUsd * rate),
                fmtDec(inv.withholdingUsd * rate),
                fmtDec(inv.netPayableUsd * rate),
                csvEsc(inv.status),
                csvEsc(inv.lastPaymentRef)
            )
            sb.appendLine(cols.joinToString(","))
        }

        return eligible.size to sb.toString().toByteArray(StandardCharsets.UTF_8)
    }

    fun shareFile(
        context: Context,
        fileName: String,
        mimeType: String,
        bytes: ByteArray,
        subject: String
    ) {
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        val safeName = fileName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
        val file = File(dir, safeName)
        file.writeBytes(bytes)

        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, subject)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(intent, subject).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
    }

    fun buildSeniatTxtPreviewTable(
        company: Company,
        invoices: List<VendorInvoice>,
        periodYyyyMm: String? = null
    ): Pair<List<String>, List<List<String>>> {
        val headers = listOf(
            "RIF Agente", "Período", "Fecha", "Op.", "Doc.", "RIF Sujeto",
            "Factura", "Control", "Total Bs.", "Base Bs.", "IVA Ret. Bs.", "Comprobante"
        )
        val cleanPeriodFilter = periodYyyyMm?.trim()?.replace("-", "")?.take(6).orEmpty()
        val eligible = invoices.filter { inv ->
            inv.hasSeniatWithholding() && (
                cleanPeriodFilter.isBlank() ||
                    inv.issueDate.replace("-", "").startsWith(cleanPeriodFilter)
                )
        }
        val agentRif = cleanRif(company.rif)
        val rows = eligible.map { inv ->
            val period = inv.issueDate.replace("-", "").take(6).takeIf { it.length == 6 } ?: "202612"
            val rate = inv.bcvRate.coerceAtLeast(1.0)
            listOf(
                agentRif,
                period,
                inv.issueDate.take(10),
                "C",
                "01",
                cleanRif(inv.supplierRif),
                inv.invoiceNumber,
                inv.controlNumber.ifBlank { "00-0000000" },
                fmtDec(inv.grossInvoiceUsd() * rate),
                fmtDec(inv.subtotalUsd * rate),
                fmtDec(inv.withholdingUsd * rate),
                inv.withholdingVoucherNo.ifBlank { "${period}00000001" }
            )
        }
        return headers to rows
    }

    fun buildPurchaseBookPreviewTable(
        invoices: List<VendorInvoice>,
        periodYyyyMm: String? = null
    ): Pair<List<String>, List<List<String>>> {
        val headers = listOf(
            "Emisión", "Proveedor", "RIF", "Factura", "Control",
            "Base USD", "IVA USD", "% Ret", "Ret. USD", "Neto USD", "Neto Bs.", "Estado"
        )
        val cleanPeriodFilter = periodYyyyMm?.trim()?.replace("-", "")?.take(6).orEmpty()
        val eligible = invoices.filter { inv ->
            cleanPeriodFilter.isBlank() || inv.issueDate.replace("-", "").startsWith(cleanPeriodFilter)
        }
        val rows = eligible.map { inv ->
            val rate = inv.bcvRate.coerceAtLeast(1.0)
            listOf(
                inv.issueDate,
                inv.supplierName,
                inv.supplierRif,
                inv.invoiceNumber,
                inv.controlNumber,
                fmtDec(inv.subtotalUsd),
                fmtDec(inv.ivaUsd),
                "${inv.withholdingPercent}%",
                fmtDec(inv.withholdingUsd),
                fmtDec(inv.netPayableUsd),
                fmtDec(inv.netPayableUsd * rate),
                inv.status
            )
        }
        return headers to rows
    }
}
