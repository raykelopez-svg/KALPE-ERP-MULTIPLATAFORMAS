package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.HistoryEdu
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.AuditLogEntry
import com.example.data.model.ErpModuleKey
import com.example.data.model.ErpUserRole
import com.example.data.model.SharedWorkspace
import com.example.data.model.WorkspaceInviteCode
import com.example.ui.components.ErpEmptyState
import com.example.ui.components.QrLabelDialog
import com.example.ui.components.StatusPill
import com.example.ui.components.formatTimestamp
import com.example.ui.theme.AmberContainer
import com.example.ui.theme.AmberTertiary
import com.example.ui.theme.CrimsonContainer
import com.example.ui.theme.CrimsonDanger
import com.example.ui.theme.CyanContainer
import com.example.ui.theme.CyanSecondary
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.NavyContainer
import com.example.ui.theme.NavyPrimary
import com.example.viewmodel.ErpWorkspaceSnapshot

/**
 * Dedicated Security, Team, Roles/Permissions & Audit Hub — completely separated from CxP/SENIAT.
 * Strictly isolated to ONLY the active project's members, invite codes, blocklist, and audit logs.
 */
@OptIn(ExperimentalLayoutApi::class, androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun TeamAuditScreen(
    snapshot: ErpWorkspaceSnapshot,
    currentUserId: String,
    activeRole: ErpUserRole,
    activeWorkspace: SharedWorkspace?,
    activeWorkspaceInviteCodes: List<WorkspaceInviteCode>,
    onSelectRole: (ErpUserRole) -> Unit,
    onCreateCustomInviteCode: (SharedWorkspace, code: String, role: ErpUserRole, label: String, maxUses: Int, areaPosition: String) -> Unit,
    onUpdateInviteCode: (WorkspaceInviteCode, ErpUserRole, String, String, Int, Boolean) -> Unit,
    onToggleInviteCodeActive: (WorkspaceInviteCode, Boolean) -> Unit,
    onDeleteInviteCode: (String) -> Unit,
    onUpdateMemberRole: (SharedWorkspace, memberUid: String, newRole: ErpUserRole) -> Unit,
    onRemoveMember: (SharedWorkspace, memberUid: String) -> Unit,
    onBlockMember: (SharedWorkspace, memberUid: String, memberEmail: String) -> Unit,
    onUnblockUser: (SharedWorkspace, targetUid: String?, targetEmail: String?) -> Unit,
    onUpdateRolePermissions: (SharedWorkspace, ErpUserRole, List<String>) -> Unit,
    onOpenQrScanner: () -> Unit,
    onNotify: (String) -> Unit
) {
    val isOwner = activeWorkspace?.isOwner(currentUserId) == true
    val companyShort = snapshot.activeCompany?.shortName ?: activeWorkspace?.name ?: "EMPRESA"

    var selectedTab by remember { mutableIntStateOf(0) } // 0=Equipo/Códigos, 1=Roles y Permisos, 2=Auditoría
    var auditSearch by remember { mutableStateOf("") }
    var showCreateCodeDialog by remember { mutableStateOf(false) }
    var editingCode by remember { mutableStateOf<WorkspaceInviteCode?>(null) }
    var qrPreviewCode by remember { mutableStateOf<WorkspaceInviteCode?>(null) }
    var blockingTarget by remember { mutableStateOf<Triple<String, String, String>?>(null) } // uid, name, email
    var selectedRoleForMatrix by remember { mutableStateOf(ErpUserRole.ALMACEN) }

    Column(modifier = Modifier.fillMaxSize().testTag("team_audit_screen")) {
        PrimaryTabRow(selectedTabIndex = selectedTab) {
            Tab(
                selected = selectedTab == 0,
                onClick = { selectedTab = 0 },
                text = { Text("Equipo (${activeWorkspace?.memberUids?.size ?: 1})", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                modifier = Modifier.testTag("team_tab_members")
            )
            Tab(
                selected = selectedTab == 1,
                onClick = { selectedTab = 1 },
                text = { Text("Roles y Áreas", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                modifier = Modifier.testTag("team_tab_roles")
            )
            Tab(
                selected = selectedTab == 2,
                onClick = { selectedTab = 2 },
                text = { Text("Auditoría (${snapshot.auditLogs.size})", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                modifier = Modifier.testTag("team_tab_audit")
            )
        }

        when (selectedTab) {
            0 -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Active Project Banner (Strictly ONLY this project)
                    item {
                        ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                        Icon(Icons.Rounded.Security, contentDescription = null, tint = NavyPrimary)
                                        Spacer(Modifier.width(8.dp))
                                        Column {
                                            Text(
                                                text = "Proyecto: ${activeWorkspace?.name ?: "Espacio Activo"}",
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Text(
                                                text = "Tu rol: ${activeRole.label} • ${activeWorkspace?.memberUids?.size ?: 1} miembro(s)",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                    StatusPill(
                                        label = if (isOwner) "PROPIETARIO" else activeRole.shortLabel,
                                        containerColor = EmeraldContainer,
                                        contentColor = EmeraldSuccess
                                    )
                                }
                                FilledTonalButton(
                                    onClick = onOpenQrScanner,
                                    modifier = Modifier.fillMaxWidth().testTag("team_scan_qr_button")
                                ) {
                                    Icon(Icons.Rounded.QrCodeScanner, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text("Escanear Código QR")
                                }
                            }
                        }
                    }

                    // Invite Codes scoped STRICTLY to this project
                    if (activeWorkspace != null && isOwner) {
                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Códigos de Acceso (${activeWorkspaceInviteCodes.size})",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "Exclusivos de '${activeWorkspace.name}'",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Button(
                                    onClick = { showCreateCodeDialog = true },
                                    modifier = Modifier.testTag("team_create_code_button")
                                ) {
                                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Nuevo Código")
                                }
                            }
                        }

                        if (activeWorkspaceInviteCodes.isEmpty()) {
                            item {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = "No hay códigos creados para este proyecto. Crea un código indicando el rol, área/cargo y límite de personas.",
                                        style = MaterialTheme.typography.bodySmall,
                                        modifier = Modifier.padding(12.dp)
                                    )
                                }
                            }
                        } else {
                            items(activeWorkspaceInviteCodes, key = { it.code }) { codeDoc ->
                                InviteCodeCard(
                                    codeDoc = codeDoc,
                                    onEdit = { editingCode = codeDoc },
                                    onShowQr = { qrPreviewCode = codeDoc },
                                    onToggleActive = { onToggleInviteCodeActive(codeDoc, it) },
                                    onDelete = { onDeleteInviteCode(codeDoc.code) }
                                )
                            }
                        }
                    }

                    // Project Members
                    if (activeWorkspace != null) {
                        item {
                            Text(
                                text = "Miembros del Proyecto (${activeWorkspace.memberUids.size})",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        items(activeWorkspace.memberUids, key = { it }) { memberUid ->
                            val memberName = activeWorkspace.memberNames[memberUid].orEmpty().ifBlank { "Usuario" }
                            val memberEmail = activeWorkspace.memberEmails[memberUid].orEmpty()
                            val memberRole = activeWorkspace.roleForUser(memberUid)
                            val memberIsOwner = memberUid == activeWorkspace.ownerUid
                            MemberRoleCard(
                                memberName = memberName,
                                memberEmail = memberEmail,
                                role = memberRole,
                                isMemberOwner = memberIsOwner,
                                canManage = isOwner && !memberIsOwner,
                                onChangeRole = { newRole -> onUpdateMemberRole(activeWorkspace, memberUid, newRole) },
                                onRemove = { onRemoveMember(activeWorkspace, memberUid) },
                                onBlock = { blockingTarget = Triple(memberUid, memberName, memberEmail) }
                            )
                        }

                        // Blocked Users section
                        val blockedCount = activeWorkspace.blockedUids.size + activeWorkspace.blockedEmails.size
                        if (isOwner && blockedCount > 0) {
                            item {
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = CrimsonContainer.copy(alpha = 0.4f),
                                    border = BorderStroke(1.dp, CrimsonDanger.copy(alpha = 0.4f)),
                                    modifier = Modifier.fillMaxWidth().testTag("blocked_users_section")
                                ) {
                                    Column(
                                        modifier = Modifier.padding(14.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(Icons.Rounded.Block, contentDescription = null, tint = CrimsonDanger, modifier = Modifier.size(18.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text(
                                                text = "Usuarios Bloqueados / Acceso Prohibido",
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = CrimsonDanger
                                            )
                                        }
                                        Text(
                                            text = "No pueden volver a ingresar a '${activeWorkspace.name}' incluso si tienen un código de invitación activo.",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        val blockedEntries = buildList {
                                            activeWorkspace.blockedEmails.forEach { em ->
                                                add(em to (null as String? to em))
                                            }
                                            activeWorkspace.blockedUids.forEach { uid ->
                                                val label = "UID ${uid.take(10)}..."
                                                add(label to (uid to null))
                                            }
                                        }
                                        blockedEntries.forEach { (display, pair) ->
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(display, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                                                OutlinedButton(
                                                    onClick = { onUnblockUser(activeWorkspace, pair.first, pair.second) }
                                                ) {
                                                    Icon(Icons.Rounded.LockOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                                                    Spacer(Modifier.width(4.dp))
                                                    Text("Desbloquear")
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

            // TAB 1: ROLES & MODULE ACCESS MATRIX
            1 -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item {
                        ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Rounded.AdminPanelSettings, contentDescription = null, tint = NavyPrimary)
                                    Spacer(Modifier.width(8.dp))
                                    Column {
                                        Text(
                                            text = "Control de Roles y Accesos por Área",
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = "Selecciona un rol para definir exactamente a qué departamentos puede entrar.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }

                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    ErpUserRole.entries.forEach { role ->
                                        FilterChip(
                                            selected = selectedRoleForMatrix == role,
                                            onClick = { selectedRoleForMatrix = role },
                                            label = { Text(role.shortLabel) },
                                            modifier = Modifier.testTag("matrix_role_${role.code.lowercase()}")
                                        )
                                    }
                                }

                                HorizontalDivider()
                                Text(
                                    text = "${selectedRoleForMatrix.label}: ${selectedRoleForMatrix.description}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = NavyPrimary,
                                    fontWeight = FontWeight.Medium
                                )

                                val currentAllowed = remember(activeWorkspace, selectedRoleForMatrix) {
                                    activeWorkspace?.allowedModuleCodesForRole(selectedRoleForMatrix)
                                        ?: selectedRoleForMatrix.defaultModuleCodes()
                                }

                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    ErpModuleKey.entries.forEach { mod ->
                                        val isEnabled = mod == ErpModuleKey.DASHBOARD || mod.code in currentAllowed
                                        Surface(
                                            shape = RoundedCornerShape(10.dp),
                                            color = if (isEnabled) EmeraldContainer.copy(alpha = 0.35f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(mod.label, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                                                    Text(mod.departmentGroup, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                                }
                                                Switch(
                                                    checked = isEnabled,
                                                    enabled = isOwner && activeWorkspace != null && mod != ErpModuleKey.DASHBOARD && selectedRoleForMatrix != ErpUserRole.GERENCIA,
                                                    onCheckedChange = { checked ->
                                                        if (activeWorkspace != null) {
                                                            val next = currentAllowed.toMutableSet()
                                                            if (checked) next.add(mod.code) else next.remove(mod.code)
                                                            next.add(ErpModuleKey.DASHBOARD.code)
                                                            onUpdateRolePermissions(activeWorkspace, selectedRoleForMatrix, next.toList())
                                                        }
                                                    },
                                                    modifier = Modifier.testTag("perm_switch_${mod.code.lowercase()}")
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Role preview selector for Owner
                    if (isOwner) {
                        item {
                            ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text("Vista previa de rol activo (Propietario)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        ErpUserRole.entries.forEach { role ->
                                            FilterChip(
                                                selected = activeRole == role,
                                                onClick = { onSelectRole(role) },
                                                label = { Text(role.shortLabel) }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // TAB 2: AUDIT LOG
            else -> {
                val filteredLogs = remember(snapshot.auditLogs, auditSearch) {
                    val q = auditSearch.trim().lowercase()
                    if (q.isEmpty()) snapshot.auditLogs
                    else snapshot.auditLogs.filter {
                        it.module.lowercase().contains(q) ||
                            it.action.lowercase().contains(q) ||
                            it.documentRef.lowercase().contains(q) ||
                            it.summary.lowercase().contains(q) ||
                            it.actorName.lowercase().contains(q)
                    }
                }
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    item {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.HistoryEdu, contentDescription = null, tint = CyanSecondary)
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "Bitácora de Auditoría (${filteredLogs.size})",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    item {
                        OutlinedTextField(
                            value = auditSearch,
                            onValueChange = { auditSearch = it },
                            label = { Text("Filtrar por módulo, acción, documento o usuario") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("audit_search_input")
                        )
                    }
                    if (filteredLogs.isEmpty()) {
                        item {
                            ErpEmptyState(
                                icon = Icons.Rounded.VerifiedUser,
                                title = "Sin registros en la bitácora",
                                subtitle = "Aprobaciones, ediciones de Gerencia, pagos CxP y anulaciones se registran automáticamente aquí."
                            )
                        }
                    } else {
                        items(filteredLogs, key = { it.id }) { entry ->
                            TeamAuditLogCard(entry)
                        }
                    }
                }
            }
        }
    }

    // Create Invite Code Dialog
    if (showCreateCodeDialog && activeWorkspace != null) {
        InviteCodeEditorDialog(
            existing = null,
            workspaceName = activeWorkspace.name,
            onDismiss = { showCreateCodeDialog = false },
            onConfirmCreate = { code, role, label, areaPos, maxUses ->
                onCreateCustomInviteCode(activeWorkspace, code, role, label, maxUses, areaPos)
                showCreateCodeDialog = false
            },
            onConfirmUpdate = { _, _, _, _, _, _ -> }
        )
    }

    // Edit Existing Invite Code Dialog
    editingCode?.let { target ->
        InviteCodeEditorDialog(
            existing = target,
            workspaceName = activeWorkspace?.name ?: target.workspaceName,
            onDismiss = { editingCode = null },
            onConfirmCreate = { _, _, _, _, _ -> },
            onConfirmUpdate = { codeDoc, role, label, areaPos, maxUses, active ->
                onUpdateInviteCode(codeDoc, role, label, areaPos, maxUses, active)
                editingCode = null
            }
        )
    }

    // QR Preview
    qrPreviewCode?.let { codeDoc ->
        QrLabelDialog(
            title = "Invitación (${codeDoc.roleEnum().label})",
            subtitle = "${codeDoc.workspaceName} • ${codeDoc.areaPosition.ifBlank { codeDoc.label }} • Usos ${codeDoc.usedCount}/${codeDoc.maxUses}",
            displayCode = codeDoc.code,
            qrPayload = codeDoc.qrPayload(),
            companyShortName = companyShort,
            onCopied = onNotify,
            onDismiss = { qrPreviewCode = null }
        )
    }

    // Confirm Block User Dialog
    blockingTarget?.let { (uid, name, email) ->
        AlertDialog(
            onDismissRequest = { blockingTarget = null },
            icon = { Icon(Icons.Rounded.Block, contentDescription = null, tint = CrimsonDanger) },
            title = { Text("Bloquear a $name") },
            text = {
                Text(
                    "Esta acción removerá a $name ($email) del proyecto y le prohibirá volver a ingresar incluso con un código de invitación activo. Podrás desbloquearlo luego si lo deseas.",
                    style = MaterialTheme.typography.bodySmall
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (activeWorkspace != null) {
                            onBlockMember(activeWorkspace, uid, email)
                        }
                        blockingTarget = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonDanger),
                    modifier = Modifier.testTag("confirm_block_user_button")
                ) {
                    Text("Bloquear Usuario")
                }
            },
            dismissButton = {
                TextButton(onClick = { blockingTarget = null }) { Text("Cancelar") }
            }
        )
    }
}

@Composable
private fun InviteCodeCard(
    codeDoc: WorkspaceInviteCode,
    onEdit: () -> Unit,
    onShowQr: () -> Unit,
    onToggleActive: (Boolean) -> Unit,
    onDelete: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, if (codeDoc.active) EmeraldSuccess.copy(alpha = 0.45f) else MaterialTheme.colorScheme.outlineVariant),
        tonalElevation = 1.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(codeDoc.code, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.ExtraBold, color = NavyPrimary)
                    Text(
                        text = "Rol: ${codeDoc.roleEnum().label} • Cupos: ${codeDoc.usedCount}/${codeDoc.maxUses}",
                        style = MaterialTheme.typography.bodySmall
                    )
                    val extra = listOf(codeDoc.areaPosition, codeDoc.label).filter { it.isNotBlank() }.joinToString(" • ")
                    if (extra.isNotBlank()) {
                        Text(extra, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Switch(checked = codeDoc.active, onCheckedChange = onToggleActive)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedButton(
                    onClick = onEdit,
                    modifier = Modifier.testTag("edit_code_${codeDoc.code}")
                ) {
                    Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Editar")
                }
                FilledTonalButton(onClick = onShowQr) {
                    Icon(Icons.Rounded.QrCode2, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Ver QR")
                }
                Spacer(Modifier.weight(1f))
                IconButton(onClick = onDelete) {
                    Icon(Icons.Rounded.Delete, contentDescription = "Eliminar código ${codeDoc.code}", tint = CrimsonDanger)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MemberRoleCard(
    memberName: String,
    memberEmail: String,
    role: ErpUserRole,
    isMemberOwner: Boolean,
    canManage: Boolean,
    onChangeRole: (ErpUserRole) -> Unit,
    onRemove: () -> Unit,
    onBlock: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isMemberOwner) "$memberName (Propietario)" else memberName,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    if (memberEmail.isNotBlank()) {
                        Text(memberEmail, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                StatusPill(label = role.shortLabel, containerColor = NavyContainer, contentColor = NavyPrimary)
            }
            if (canManage) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    ErpUserRole.entries.forEach { target ->
                        FilterChip(
                            selected = role == target,
                            onClick = { if (role != target) onChangeRole(target) },
                            label = { Text(target.shortLabel) }
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = onRemove) {
                        Text("Remover")
                    }
                    FilledTonalButton(
                        onClick = onBlock,
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = CrimsonContainer,
                            contentColor = CrimsonDanger
                        )
                    ) {
                        Icon(Icons.Rounded.Block, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Bloquear Acceso")
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun InviteCodeEditorDialog(
    existing: WorkspaceInviteCode?,
    workspaceName: String,
    onDismiss: () -> Unit,
    onConfirmCreate: (code: String, role: ErpUserRole, label: String, areaPosition: String, maxUses: Int) -> Unit,
    onConfirmUpdate: (codeDoc: WorkspaceInviteCode, role: ErpUserRole, label: String, areaPosition: String, maxUses: Int, active: Boolean) -> Unit
) {
    var code by remember { mutableStateOf(existing?.code ?: "ERP-2026") }
    var selectedRole by remember { mutableStateOf(existing?.roleEnum() ?: ErpUserRole.ALMACEN) }
    var areaPosition by remember { mutableStateOf(existing?.areaPosition ?: "") }
    var label by remember { mutableStateOf(existing?.label ?: "") }
    var maxUsesText by remember { mutableStateOf((existing?.maxUses ?: 5).toString()) }
    var active by remember { mutableStateOf(existing?.active ?: true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Nuevo Código ($workspaceName)" else "Editar Código ${existing.code}") },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = code,
                    onValueChange = { code = it.uppercase() },
                    enabled = existing == null,
                    label = { Text("Código (4-32 caract.)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("invite_code_input")
                )
                Text("Rol asignado:", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    ErpUserRole.entries.forEach { role ->
                        FilterChip(
                            selected = selectedRole == role,
                            onClick = { selectedRole = role },
                            label = { Text(role.shortLabel) }
                        )
                    }
                }
                OutlinedTextField(
                    value = areaPosition,
                    onValueChange = { areaPosition = it },
                    label = { Text("Área o Cargo (ej. Analista de Nómina / Líder Zona Este)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("invite_area_position_input")
                )
                OutlinedTextField(
                    value = label,
                    onValueChange = { label = it },
                    label = { Text("Nota / Descripción (opcional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = maxUsesText,
                    onValueChange = { maxUsesText = it.filter { ch -> ch.isDigit() } },
                    label = { Text("Cantidad máxima de personas (1-500)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("invite_max_uses_input")
                )
                if (existing != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Código Activo", style = MaterialTheme.typography.bodyMedium)
                        Switch(checked = active, onCheckedChange = { active = it })
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val maxUses = maxUsesText.toIntOrNull()?.coerceIn(1, 500) ?: 5
                    if (existing == null) {
                        onConfirmCreate(code, selectedRole, label, areaPosition, maxUses)
                    } else {
                        onConfirmUpdate(existing, selectedRole, label, areaPosition, maxUses, active)
                    }
                },
                enabled = code.trim().length >= 4,
                modifier = Modifier.testTag("save_invite_code_button")
            ) {
                Text(if (existing == null) "Crear Código" else "Guardar Cambios")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}

@Composable
private fun TeamAuditLogCard(entry: AuditLogEntry) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    StatusPill(label = entry.module, containerColor = CyanContainer, contentColor = NavyPrimary)
                    Text(entry.action.replace('_', ' '), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                }
                StatusPill(label = entry.roleEnum().shortLabel, containerColor = EmeraldContainer.copy(alpha = 0.7f), contentColor = EmeraldSuccess)
            }
            Text(entry.summary, style = MaterialTheme.typography.bodySmall)
            Text(
                text = "Ref: ${entry.documentRef.ifBlank { "-" }} • ${entry.actorName} • ${formatTimestamp(entry.createdAt)}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
