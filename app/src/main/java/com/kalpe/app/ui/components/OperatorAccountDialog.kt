package com.kalpe.app.ui.components

import com.kalpe.app.ui.theme.kalpeColors
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.kalpe.app.data.firebase.LocalLinkedOperator
import com.kalpe.app.data.firebase.OperatorAccessManager
import com.kalpe.app.data.model.ErpUserRole
import com.kalpe.app.ui.theme.CyanSecondary
import com.kalpe.app.ui.theme.EmeraldSuccess
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.launch

/**
 * In-app dialog allowing the user to view linked Username+Password operators for their Google
 * account, add/link a new operator profile, or unlock/switch the active operator cleanly.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OperatorAccountDialog(
    activeOperator: LocalLinkedOperator?,
    onDismiss: () -> Unit,
    onOperatorChanged: (LocalLinkedOperator?) -> Unit,
    onNotify: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val currentUser = Firebase.auth.currentUser
    val uid = currentUser?.uid.orEmpty()
    val googleEmail = currentUser?.email.orEmpty()

    var profiles by remember {
        mutableStateOf(OperatorAccessManager.listLocalProfiles(context).filter { it.linkedGoogleUid == uid })
    }
    var showAddForm by remember { mutableStateOf(false) }
    var switchTarget by remember { mutableStateOf<LocalLinkedOperator?>(null) }
    var switchPassword by remember { mutableStateOf("") }
    var switchError by remember { mutableStateOf<String?>(null) }

    var newFullName by remember { mutableStateOf("") }
    var newUsername by remember { mutableStateOf("") }
    var newPassword by remember { mutableStateOf("") }
    var newRole by remember { mutableStateOf(ErpUserRole.GERENCIA) }
    var isSaving by remember { mutableStateOf(false) }
    var formError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(uid) {
        if (uid.isNotBlank()) {
            profiles = OperatorAccessManager.syncCloudOperatorsToLocal(context)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.VerifiedUser, contentDescription = null, tint = kalpeColors.slate) },
        title = { Text("Usuario y Clave Vinculados", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "Correo Google vinculado: ${googleEmail.ifBlank { "Sesión activa" }}",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (activeOperator != null) {
                                "Operador activo: @${activeOperator.username} (${activeOperator.displayName})"
                            } else {
                                "Operador activo: Sesión directa Google"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                if (profiles.isEmpty() && !showAddForm) {
                    Text(
                        text = "Aún no tienes un usuario y clave vinculados a este correo. Créalo ahora para entrar con usuario y clave en futuros inicios.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                profiles.forEach { op ->
                    val isCurrent = activeOperator?.username.equals(op.username, ignoreCase = true)
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (isCurrent) EmeraldSuccess.copy(alpha = 0.12f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                        border = BorderStroke(
                            1.dp,
                            if (isCurrent) EmeraldSuccess else MaterialTheme.colorScheme.outlineVariant
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Rounded.Person, contentDescription = null, tint = if (isCurrent) EmeraldSuccess else MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text("@${op.username} • ${op.displayName}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                Text("Cargo sug.: ${op.roleEnum().label}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            if (!isCurrent) {
                                TextButton(
                                    onClick = {
                                        switchTarget = op
                                        switchPassword = ""
                                        switchError = null
                                    }
                                ) { Text("Usar") }
                            } else {
                                Text("Activo", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = kalpeColors.success)
                            }
                            IconButton(
                                onClick = {
                                    scope.launch {
                                        OperatorAccessManager.deleteOperatorFromCloud(context, op.id, op.username)
                                        profiles = OperatorAccessManager.listLocalProfiles(context).filter { it.linkedGoogleUid == uid }
                                        onOperatorChanged(OperatorAccessManager.activeOperator.value)
                                        onNotify("Usuario @${op.username} desvinculado.")
                                    }
                                }
                            ) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Desvincular usuario", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }

                switchTarget?.let { target ->
                    HorizontalDivider()
                    Text("Validar clave de @${target.username}", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                    if (switchError != null) {
                        Text(switchError!!, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                    }
                    OutlinedTextField(
                        value = switchPassword,
                        onValueChange = { switchPassword = it },
                        label = { Text("Clave o PIN de @${target.username}") },
                        leadingIcon = { Icon(Icons.Rounded.Key, contentDescription = null) },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = { switchTarget = null }) { Text("Cancelar") }
                        Button(
                            onClick = {
                                val res = OperatorAccessManager.verifyLocalCredentials(context, target.username, switchPassword)
                                res.onSuccess { verified ->
                                    OperatorAccessManager.setActiveOperator(context, verified)
                                    onOperatorChanged(verified)
                                    switchTarget = null
                                    onNotify("Operador cambiado a @${verified.username}")
                                }.onFailure { err ->
                                    switchError = err.message
                                }
                            }
                        ) { Text("Confirmar") }
                    }
                }

                if (showAddForm) {
                    HorizontalDivider()
                    Text("Nuevo usuario vinculado a ${googleEmail.ifBlank { "Google" }}", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                    if (formError != null) {
                        Text(formError!!, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                    }
                    OutlinedTextField(
                        value = newFullName,
                        onValueChange = { newFullName = it },
                        label = { Text("Nombre completo *") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = newUsername,
                        onValueChange = { newUsername = it.lowercase() },
                        label = { Text("Usuario (ej. alopez) *") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = newPassword,
                        onValueChange = { newPassword = it },
                        label = { Text("Clave / PIN (mín. 4 caracteres) *") },
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        ErpUserRole.entries.forEach { r ->
                            FilterChip(
                                selected = newRole == r,
                                onClick = { newRole = r },
                                label = { Text(r.shortLabel) }
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = { showAddForm = false }) { Text("Cancelar") }
                        Button(
                            onClick = {
                                formError = null
                                isSaving = true
                                scope.launch {
                                    val res = OperatorAccessManager.linkAndSaveOperatorToCloud(
                                        context = context,
                                        rawUsername = newUsername,
                                        displayName = newFullName,
                                        rawPassword = newPassword,
                                        preferredRole = newRole
                                    )
                                    isSaving = false
                                    res.onSuccess { created ->
                                        profiles = OperatorAccessManager.listLocalProfiles(context).filter { it.linkedGoogleUid == uid }
                                        onOperatorChanged(created)
                                        showAddForm = false
                                        newFullName = ""
                                        newUsername = ""
                                        newPassword = ""
                                        onNotify("Usuario @${created.username} vinculado a tu correo Google.")
                                    }.onFailure { err ->
                                        formError = err.message
                                    }
                                }
                            },
                            enabled = !isSaving
                        ) {
                            if (isSaving) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            } else {
                                Icon(Icons.Rounded.Link, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Guardar y Vincular")
                            }
                        }
                    }
                } else {
                    OutlinedButton(
                        onClick = { showAddForm = true },
                        modifier = Modifier.fillMaxWidth().testTag("dialog_add_linked_operator_button")
                    ) {
                        Icon(Icons.Rounded.PersonAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Crear Nuevo Usuario y Clave")
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Cerrar") }
        }
    )
}
