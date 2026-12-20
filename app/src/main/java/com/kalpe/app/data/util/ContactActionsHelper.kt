package com.kalpe.app.data.util

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import java.net.URLEncoder

/**
 * Safe Android intent launchers for Supplier and Client commercial directory cards.
 * Every action fails gracefully with a clear Spanish message if the device lacks a compatible app.
 */
object ContactActionsHelper {

    fun dialPhone(context: Context, phone: String, onNotify: (String) -> Unit) {
        val cleaned = phone.trim().replace(Regex("[^+0-9]"), "")
        if (cleaned.length < 5) {
            onNotify("No hay un número telefónico válido registrado.")
            return
        }
        runCatching {
            val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:$cleaned")).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }.onFailure {
            onNotify("No se encontró una aplicación de teléfono en este dispositivo.")
        }
    }

    fun openWhatsApp(context: Context, phone: String, message: String = "", onNotify: (String) -> Unit) {
        val digits = phone.trim().replace(Regex("[^0-9]"), "")
        if (digits.length < 7) {
            onNotify("Agrega un número de WhatsApp válido (incluye código de país si aplica).")
            return
        }
        val normalized = if (digits.length == 11 && digits.startsWith("0")) {
            "58${digits.drop(1)}"
        } else if (digits.length == 10 && digits.startsWith("4")) {
            "58$digits"
        } else {
            digits
        }
        val encodedText = if (message.isNotBlank()) {
            "?text=" + URLEncoder.encode(message.trim(), "UTF-8").replace("+", "%20")
        } else ""
        val uri = Uri.parse("https://wa.me/$normalized$encodedText")
        runCatching {
            val intent = Intent(Intent.ACTION_VIEW, uri).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }.onFailure {
            onNotify("No se pudo abrir WhatsApp ni un navegador web para contactar al número.")
        }
    }

    fun sendEmail(context: Context, emails: List<String>, subject: String = "", onNotify: (String) -> Unit) {
        val cleanEmails = emails.map { it.trim() }.filter { it.contains("@") }.distinct()
        if (cleanEmails.isEmpty()) {
            onNotify("No hay correos corporativos válidos registrados.")
            return
        }
        runCatching {
            val intent = Intent(Intent.ACTION_SENDTO).apply {
                data = Uri.parse("mailto:")
                putExtra(Intent.EXTRA_EMAIL, cleanEmails.toTypedArray())
                if (subject.isNotBlank()) putExtra(Intent.EXTRA_SUBJECT, subject.trim())
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }.onFailure {
            onNotify("No se encontró una aplicación de correo configurada en este dispositivo.")
        }
    }

    fun copyToClipboard(context: Context, label: String, value: String, onNotify: (String) -> Unit) {
        val trimmed = value.trim()
        if (trimmed.isBlank()) {
            onNotify("No hay dato para copiar.")
            return
        }
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        if (clipboard == null) {
            onNotify("No se pudo acceder al portapapeles del dispositivo.")
            return
        }
        clipboard.setPrimaryClip(ClipData.newPlainText(label, trimmed))
        onNotify("$label copiado: $trimmed")
    }
}
