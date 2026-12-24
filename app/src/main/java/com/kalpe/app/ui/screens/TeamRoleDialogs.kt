package com.kalpe.app.ui.screens

import com.kalpe.app.ui.theme.kalpeColors
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoMode
import androidx.compose.material.icons.rounded.Business
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.kalpe.app.data.model.Company
import com.kalpe.app.data.model.CustomRoleDefinition
import com.kalpe.app.data.model.ErpActionPermission
import com.kalpe.app.data.model.ErpModuleKey
import com.kalpe.app.data.model.ErpUserRole
import com.kalpe.app.data.model.RoleOption
import com.kalpe.app.data.model.SharedWorkspace
import com.kalpe.app.data.model.WorkspaceInviteCode
import com.kalpe.app.ui.components.StatusPill
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CompanyAccessCodeCard(
    company: Company,
    activeCode: WorkspaceInviteCode?,
    companyCodes: List<WorkspaceInviteCode> = emptyList(),
    workspace: SharedWorkspace,
    isOwner: Boolean,
    onGenerateOrRotate: () -> Unit,
    onCreateCustomCode: () -> Unit = {},
    onEditCode: (WorkspaceInviteCode) -> Unit,
    onShowQr: (WorkspaceInviteCode) -> Unit,
    onToggleCodeActive: (WorkspaceInviteCode, Boolean) -> Unit = { _, _ -> },
    onDeleteCode: (String) -> Unit = {}
) {
    val secondaryCodes = remember(companyCodes, activeCode?.code) {
        companyCodes
            .filter { it.code != activeCode?.code }
            .sortedWith(compareByDescending<WorkspaceInviteCode> { it.active }.thenBy { it.code })
    }
    var showHistory by remember(company.id) { mutableStateOf(false) }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = 1.dp,
            color = if (activeCode != null) kalpeColors.success.copy(alpha = 0.45f) else kalpeColors.warning.copy(alpha = 0.45f)
        ),
        tonalElevation = 1.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("company_access_code_card_${company.id}")
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Rounded.Business, contentDescription = null, tint = kalpeColors.navy, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Column {
                        Text(
                            text = company.shortName.ifBlank { company.name },
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        if (company.rif.isNotBlank()) {
                            Text(
                                text = "RIF: ${company.rif}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                StatusPill(
                    label = if (activeCode != null) "Código Único Activo" else "Sin Código",
                    containerColor = if (activeCode != null) kalpeColors.successContainer else kalpeColors.warningContainer,
                    contentColor = if (activeCode != null) kalpeColors.success else kalpeColors.warning
                )
            }

            if (activeCode != null) {
                val roleLabel = workspace.roleLabelForCode(activeCode.assignedRole)
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = activeCode.code,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = kalpeColors.navy
                        )
                        Text(
                            text = "Cupos usados: ${activeCode.usedCount} / ${activeCode.maxUses} • Rol base: $roleLabel",
                            style = MaterialTheme.typography.bodySmall
                        )
                        val note = listOf(activeCode.areaPosition, activeCode.label).filter { it.isNotBlank() }.joinToString(" • ")
                        if (note.isNotBlank()) {
                            Text(note, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilledTonalButton(
                        onClick = { onShowQr(activeCode) },
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier.testTag("company_show_qr_${company.id}")
                    ) {
                        Icon(Icons.Rounded.QrCode2, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Ver Código QR")
                    }
                    if (isOwner) {
                        OutlinedButton(
                            onClick = { onEditCode(activeCode) },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            modifier = Modifier.testTag("company_edit_code_${company.id}")
                        ) {
                            Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Editar Cupo y Rol")
                        }
                        OutlinedButton(
                            onClick = onGenerateOrRotate,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            modifier = Modifier.testTag("company_rotate_code_${company.id}")
                        ) {
                            Icon(Icons.Rounded.AutoMode, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Regenerar Código")
                        }
                        OutlinedButton(
                            onClick = onCreateCustomCode,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            modifier = Modifier.testTag("company_create_custom_code_${company.id}")
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Personalizado")
                        }
                    }
                }
            } else {
                Text(
                    text = "Genera el código único e irrepetible de esta empresa con su código QR y cupo de empleados.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (isOwner) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Button(
                            onClick = onGenerateOrRotate,
                            modifier = Modifier.testTag("company_generate_code_${company.id}")
                        ) {
                            Icon(Icons.Rounded.QrCode2, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Generar Código Único")
                        }
                        OutlinedButton(
                            onClick = onCreateCustomCode,
                            modifier = Modifier.testTag("company_create_custom_code_${company.id}")
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Personalizado")
                        }
                    }
                }
            }

            if (isOwner && secondaryCodes.isNotEmpty()) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                TextButton(
                    onClick = { showHistory = !showHistory },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("company_codes_history_toggle_${company.id}")
                ) {
                    Icon(
                        imageVector = if (showHistory) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    val activeExtra = secondaryCodes.count { it.active }
                    val labelText = if (activeExtra > 0) {
                        "Otros códigos e historial (${secondaryCodes.size} • $activeExtra activo(s))"
                    } else {
                        "Historial de códigos de esta empresa (${secondaryCodes.size})"
                    }
                    Text(labelText, modifier = Modifier.weight(1f))
                }
                AnimatedVisibility(visible = showHistory) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        secondaryCodes.forEach { codeDoc ->
                            val roleLabel = workspace.roleLabelForCode(codeDoc.assignedRole)
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                border = BorderStroke(
                                    1.dp,
                                    if (codeDoc.active) kalpeColors.success.copy(alpha = 0.4f)
                                    else MaterialTheme.colorScheme.outlineVariant
                                ),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Row(
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = codeDoc.code,
                                                    style = MaterialTheme.typography.titleSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    color = kalpeColors.navy
                                                )
                                                StatusPill(
                                                    label = if (codeDoc.active) "Activo" else "Inactivo",
                                                    containerColor = if (codeDoc.active) kalpeColors.successContainer else kalpeColors.slateContainer,
                                                    contentColor = if (codeDoc.active) kalpeColors.success else kalpeColors.slate
                                                )
                                            }
                                            Text(
                                                text = "Rol: $roleLabel • Cupos: ${codeDoc.usedCount}/${codeDoc.maxUses}",
                                                style = MaterialTheme.typography.bodySmall
                                            )
                                            val extra = listOf(codeDoc.areaPosition, codeDoc.label)
                                                .filter { it.isNotBlank() }
                                                .joinToString(" • ")
                                            if (extra.isNotBlank()) {
                                                Text(
                                                    text = extra,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                        Switch(
                                            checked = codeDoc.active,
                                            onCheckedChange = { onToggleCodeActive(codeDoc, it) }
                                        )
                                    }
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        OutlinedButton(
                                            onClick = { onEditCode(codeDoc) },
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                            modifier = Modifier.testTag("edit_code_${codeDoc.code}")
                                        ) {
                                            Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Editar")
                                        }
                                        FilledTonalButton(
                                            onClick = { onShowQr(codeDoc) },
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                        ) {
                                            Icon(Icons.Rounded.QrCode2, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("QR")
                                        }
                                        Spacer(Modifier.weight(1f))
                                        IconButton(onClick = { onDeleteCode(codeDoc.code) }) {
                                            Icon(
                                                Icons.Rounded.Delete,
                                                contentDescription = "Eliminar código ${codeDoc.code}",
                                                tint = kalpeColors.danger
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CompanyUniqueCodeDialog(
    company: Company,
    roleOptions: List<RoleOption>,
    hasExistingCode: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (roleCode: String, maxUses: Int, areaPosition: String, label: String) -> Unit
) {
    var selectedRoleCode by remember { mutableStateOf(ErpUserRole.ALMACEN.code) }
    var maxUsesText by remember { mutableStateOf("10") }
    var areaPosition by remember { mutableStateOf("") }
    var label by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                if (hasExistingCode) "Regenerar Código Único — ${company.shortName}"
                else "Generar Código Único — ${company.shortName}"
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = if (hasExistingCode) {
                        "Se generará un código nuevo e irrepetible verificado en el servidor y se desactivará el anterior de esta empresa. Luego podrás asignar a cada empleado su rol, usuario y clave."
                    } else {
                        "El sistema creará un código único e irrepetible exclusivo para ${company.shortName} con su código QR y límite de empleados."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text("Rol inicial sugerido:", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    roleOptions.forEach { option ->
                        FilterChip(
                            selected = selectedRoleCode == option.code,
                            onClick = { selectedRoleCode = option.code },
                            label = { Text(option.label) }
                        )
                    }
                }
                OutlinedTextField(
                    value = maxUsesText,
                    onValueChange = { maxUsesText = it.filter { ch -> ch.isDigit() } },
                    label = { Text("Cupo máximo de empleados (1 a 500) *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("company_code_max_uses_input")
                )
                OutlinedTextField(
                    value = areaPosition,
                    onValueChange = { areaPosition = it },
                    label = { Text("Área o cargo por defecto (opcional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = label,
                    onValueChange = { label = it },
                    label = { Text("Descripción interna (opcional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val uses = (maxUsesText.toIntOrNull() ?: 10).coerceIn(1, 500)
                    onConfirm(selectedRoleCode, uses, areaPosition.trim(), label.trim())
                },
                modifier = Modifier.testTag("confirm_company_unique_code_button")
            ) {
                Text(if (hasExistingCode) "Regenerar Código" else "Generar Código")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}

@Composable
internal fun CustomRoleConstructorDialog(
    existing: CustomRoleDefinition?,
    availableModules: List<ErpModuleKey> = ErpModuleKey.entries,
    onDismiss: () -> Unit,
    onSave: (CustomRoleDefinition) -> Unit
) {
    var label by remember(existing) { mutableStateOf(existing?.label.orEmpty()) }
    var description by remember(existing) { mutableStateOf(existing?.description.orEmpty()) }
    var selectedModules by remember(existing) {
        mutableStateOf(
            if (existing != null && existing.allowedModules.isNotEmpty()) {
                (existing.allowedModules + ErpModuleKey.DASHBOARD.code).toSet()
            } else {
                setOf(ErpModuleKey.DASHBOARD.code)
            }
        )
    }
    var grantedActions by remember(existing) {
        mutableStateOf(existing?.grantedActions() ?: setOf(ErpActionPermission.EXPORT_DATA))
    }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(if (existing == null) "Crear Rol Personalizado" else "Editar Rol: ${existing.label}")
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = label,
                    onValueChange = {
                        label = it
                        errorMsg = null
                    },
                    label = { Text("Nombre del rol *") },
                    placeholder = { Text("Ejemplo: Coordinador de Compras y Logística") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("custom_role_label_input")
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Descripción de responsabilidades (opcional)") },
                    minLines = 1,
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )

                HorizontalDivider()
                Text(
                    text = "Módulos y acciones permitidas",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Activa cada módulo para desplegar y configurar las acciones que le corresponden.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    availableModules.forEach { mod ->
                        val checked = mod == ErpModuleKey.DASHBOARD || mod.code in selectedModules
                        val moduleActions = remember(mod) {
                            com.kalpe.app.data.model.ModulePermissionCatalog.actionPermissionsForModule(mod)
                        }
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (checked) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(mod.label, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                                        Text(mod.departmentGroup, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    Switch(
                                        checked = checked,
                                        enabled = mod != ErpModuleKey.DASHBOARD,
                                        onCheckedChange = { on ->
                                            selectedModules = if (on) selectedModules + mod.code else selectedModules - mod.code
                                        }
                                    )
                                }
                                AnimatedVisibility(visible = checked && moduleActions.isNotEmpty()) {
                                    Column(
                                        modifier = Modifier.padding(start = 8.dp, bottom = 4.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                                        moduleActions.forEach { action ->
                                            val actionChecked = action in grantedActions
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(action.label, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Medium)
                                                    Text(action.description, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                                }
                                                Switch(
                                                    checked = actionChecked,
                                                    onCheckedChange = { on ->
                                                        grantedActions = if (on) grantedActions + action else grantedActions - action
                                                    },
                                                    modifier = Modifier.testTag("custom_role_action_${action.key.lowercase(Locale.ROOT)}")
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                errorMsg?.let { Text(it, style = MaterialTheme.typography.labelSmall, color = kalpeColors.danger) }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val cleanLabel = label.trim()
                    if (cleanLabel.length < 3) {
                        errorMsg = "Escribe un nombre de al menos 3 caracteres para el rol."
                        return@Button
                    }
                    val code = existing?.code?.takeIf { it.isNotBlank() } ?: buildCustomRoleCode(cleanLabel)
                    onSave(
                        CustomRoleDefinition(
                            code = code,
                            label = cleanLabel,
                            description = description.trim(),
                            allowedModules = (selectedModules + ErpModuleKey.DASHBOARD.code).toList().sorted(),
                            canApprovePurchases = ErpActionPermission.APPROVE_PURCHASES in grantedActions,
                            canReceivePurchases = ErpActionPermission.RECEIVE_PURCHASES in grantedActions,
                            canPayInvoices = ErpActionPermission.PAY_INVOICES in grantedActions,
                            canVoidNotes = ErpActionPermission.VOID_NOTES in grantedActions,
                            canManageCatalogs = ErpActionPermission.MANAGE_CATALOGS in grantedActions,
                            canManageMaintenance = ErpActionPermission.MANAGE_MAINTENANCE in grantedActions,
                            canManageQuotes = ErpActionPermission.MANAGE_QUOTES in grantedActions,
                            canManageSales = ErpActionPermission.MANAGE_SALES in grantedActions,
                            canExportData = ErpActionPermission.EXPORT_DATA in grantedActions
                        )
                    )
                },
                modifier = Modifier.testTag("save_custom_role_button")
            ) {
                Text(if (existing == null) "Guardar Rol" else "Actualizar Rol")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}

private fun buildCustomRoleCode(label: String): String {
    val slug = label.uppercase(Locale.ROOT)
        .replace(Regex("[^A-Z0-9]+"), "_")
        .trim('_')
        .take(24)
        .ifBlank { "ROL" }
    return "CUSTOM_$slug"
}
