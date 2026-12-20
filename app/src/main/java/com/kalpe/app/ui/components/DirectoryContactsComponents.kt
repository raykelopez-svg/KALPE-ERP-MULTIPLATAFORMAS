package com.kalpe.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Chat
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material3.AssistChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kalpe.app.data.model.DirectoryContact
import com.kalpe.app.data.util.ContactActionsHelper
import com.kalpe.app.data.util.GeoDistanceHelper
import com.kalpe.app.ui.theme.kalpeColors

/**
 * Reusable quick-contact action bar for Supplier and Client commercial directory cards.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DirectoryQuickActionRow(
    phone: String,
    whatsapp: String = "",
    emails: List<String>,
    rif: String = "",
    mapsUrl: String = "",
    address: String = "",
    entityLabel: String = "",
    onNotify: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val effectiveWa = whatsapp.ifBlank { phone }
    val cleanEmails = emails.map { it.trim() }.filter { it.contains("@") }.distinct()
    val hasAny = phone.isNotBlank() || effectiveWa.isNotBlank() || cleanEmails.isNotEmpty() ||
        rif.isNotBlank() || mapsUrl.isNotBlank() || address.isNotBlank()
    if (!hasAny) return

    FlowRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        if (phone.isNotBlank()) {
            AssistChip(
                onClick = { ContactActionsHelper.dialPhone(context, phone, onNotify) },
                label = { Text("Llamar") },
                leadingIcon = { Icon(Icons.Rounded.Call, contentDescription = "Llamar", modifier = Modifier.size(16.dp)) }
            )
        }
        if (effectiveWa.isNotBlank()) {
            AssistChip(
                onClick = {
                    val msg = if (entityLabel.isNotBlank()) "Hola, les escribimos respecto a $entityLabel." else ""
                    ContactActionsHelper.openWhatsApp(context, effectiveWa, msg, onNotify)
                },
                label = { Text("WhatsApp") },
                leadingIcon = { Icon(Icons.Rounded.Chat, contentDescription = "Abrir WhatsApp", modifier = Modifier.size(16.dp)) }
            )
        }
        if (cleanEmails.isNotEmpty()) {
            AssistChip(
                onClick = {
                    ContactActionsHelper.sendEmail(
                        context = context,
                        emails = cleanEmails,
                        subject = if (entityLabel.isNotBlank()) "Contacto comercial — $entityLabel" else "",
                        onNotify = onNotify
                    )
                },
                label = { Text(if (cleanEmails.size > 1) "Correos (${cleanEmails.size})" else "Correo") },
                leadingIcon = { Icon(Icons.Rounded.Email, contentDescription = "Enviar correo", modifier = Modifier.size(16.dp)) }
            )
        }
        if (mapsUrl.isNotBlank() || address.isNotBlank()) {
            AssistChip(
                onClick = {
                    GeoDistanceHelper.openGoogleMapsLocation(
                        context = context,
                        mapsUrl = mapsUrl,
                        address = address.ifBlank { entityLabel }
                    )
                },
                label = { Text("Maps") },
                leadingIcon = { Icon(Icons.Rounded.Map, contentDescription = "Ver ubicación en Google Maps", modifier = Modifier.size(16.dp)) }
            )
        }
        if (rif.isNotBlank()) {
            AssistChip(
                onClick = { ContactActionsHelper.copyToClipboard(context, "RIF", rif, onNotify) },
                label = { Text("Copiar RIF") },
                leadingIcon = { Icon(Icons.Rounded.ContentCopy, contentDescription = "Copiar RIF", modifier = Modifier.size(15.dp)) }
            )
        }
    }
}

/**
 * Reusable editor for managing multiple contact persons / managers ("Encargados")
 * across Suppliers, Clients/Structures, and Sales Offers.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DirectoryContactsEditor(
    title: String = "Encargados y Personas de Contacto",
    contacts: List<DirectoryContact>,
    onContactsChange: (List<DirectoryContact>) -> Unit,
    testTagPrefix: String = "dir_contact"
) {
    var name by remember { mutableStateOf("") }
    var role by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var validationError by remember { mutableStateOf<String?>(null) }

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(Icons.Rounded.Person, contentDescription = null, tint = kalpeColors.navy, modifier = Modifier.size(18.dp))
                Text(
                    text = "$title (${contacts.size})",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = kalpeColors.navy
                )
            }

            if (contacts.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    contacts.forEachIndexed { index, contact ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(
                                1.dp,
                                if (contact.isPrimary) kalpeColors.navy.copy(alpha = 0.55f) else MaterialTheme.colorScheme.outlineVariant
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 10.dp, end = 2.dp, top = 6.dp, bottom = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = buildString {
                                            append(contact.name.ifBlank { "Contacto" })
                                            if (contact.role.isNotBlank()) append(" • ${contact.role}")
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    val sub = listOf(contact.phone, contact.email).filter { it.isNotBlank() }.joinToString(" • ")
                                    if (sub.isNotBlank()) {
                                        Text(
                                            text = sub,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                IconButton(
                                    onClick = {
                                        onContactsChange(
                                            contacts.mapIndexed { i, c -> c.copy(isPrimary = i == index) }
                                        )
                                    }
                                ) {
                                    Icon(
                                        imageVector = if (contact.isPrimary) Icons.Rounded.Star else Icons.Rounded.StarOutline,
                                        contentDescription = if (contact.isPrimary) "Contacto principal" else "Marcar como principal",
                                        tint = if (contact.isPrimary) kalpeColors.warning else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        val remaining = contacts.filterIndexed { i, _ -> i != index }
                                        val normalized = if (remaining.isNotEmpty() && remaining.none { it.isPrimary }) {
                                            remaining.mapIndexed { i, c -> if (i == 0) c.copy(isPrimary = true) else c }
                                        } else remaining
                                        onContactsChange(normalized)
                                    }
                                ) {
                                    Icon(
                                        Icons.Rounded.DeleteOutline,
                                        contentDescription = "Quitar contacto",
                                        tint = kalpeColors.danger,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it; validationError = null },
                    label = { Text("Nombre del encargado") },
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("${testTagPrefix}_name_input")
                )
                OutlinedTextField(
                    value = role,
                    onValueChange = { role = it },
                    label = { Text("Cargo / Área") },
                    placeholder = { Text("Ej. Pagos") },
                    singleLine = true,
                    modifier = Modifier.weight(0.8f)
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it; validationError = null },
                    label = { Text("Teléfono / WhatsApp") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = email,
                    onValueChange = { email = it; validationError = null },
                    label = { Text("Correo corporativo") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }
            validationError?.let { err ->
                Text(err, style = MaterialTheme.typography.labelSmall, color = kalpeColors.danger)
            }
            FilledTonalButton(
                onClick = {
                    val cleanName = name.trim()
                    val cleanEmail = email.trim()
                    val cleanPhone = phone.trim()
                    when {
                        cleanName.length < 2 -> validationError = "Indica al menos el nombre del encargado."
                        cleanEmail.isNotBlank() && !cleanEmail.contains("@") -> validationError = "El correo debe incluir '@'."
                        else -> {
                            val newItem = DirectoryContact(
                                name = cleanName,
                                role = role.trim(),
                                phone = cleanPhone,
                                email = cleanEmail.lowercase(),
                                isPrimary = contacts.isEmpty()
                            )
                            onContactsChange(contacts + newItem)
                            name = ""
                            role = ""
                            phone = ""
                            email = ""
                            validationError = null
                        }
                    }
                },
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                modifier = Modifier.testTag("${testTagPrefix}_add_button")
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Agregar Encargado")
            }
        }
    }
}

/**
 * Reusable corporate email chip list editor.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CorporateEmailsEditor(
    title: String = "Correos Corporativos",
    emails: List<String>,
    onEmailsChange: (List<String>) -> Unit,
    testTagPrefix: String = "corp_email"
) {
    var draft by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }

    Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = kalpeColors.navy
        )
        if (emails.isNotEmpty()) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                emails.forEach { email ->
                    InputChip(
                        selected = true,
                        onClick = { onEmailsChange(emails.filterNot { it == email }) },
                        label = { Text(email, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        trailingIcon = {
                            Icon(Icons.Rounded.Close, contentDescription = "Quitar correo $email", modifier = Modifier.size(16.dp))
                        }
                    )
                }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = draft,
                onValueChange = { draft = it; error = null },
                label = { Text("Agregar correo corporativo") },
                placeholder = { Text("administracion@empresa.com") },
                singleLine = true,
                modifier = Modifier
                    .weight(1f)
                    .testTag("${testTagPrefix}_input")
            )
            OutlinedButton(
                onClick = {
                    val clean = draft.trim().lowercase()
                    if (!clean.contains("@") || clean.length < 5) {
                        error = "Ingresa un correo válido."
                    } else if (clean !in emails) {
                        onEmailsChange(emails + clean)
                        draft = ""
                        error = null
                    } else {
                        draft = ""
                    }
                },
                modifier = Modifier.testTag("${testTagPrefix}_add_button")
            ) {
                Icon(Icons.Rounded.Add, contentDescription = "Agregar correo", modifier = Modifier.size(16.dp))
            }
        }
        error?.let {
            Text(it, style = MaterialTheme.typography.labelSmall, color = kalpeColors.danger)
        }
        Spacer(Modifier.height(2.dp))
    }
}
