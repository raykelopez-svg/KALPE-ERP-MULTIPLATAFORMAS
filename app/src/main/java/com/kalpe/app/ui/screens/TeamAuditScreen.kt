package com.kalpe.app.ui.screens

import com.kalpe.app.ui.components.spotlightTarget

import com.kalpe.app.ui.theme.kalpeColors
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.HistoryEdu
import androidx.compose.material.icons.rounded.Lock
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
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kalpe.app.data.industrial.IndustryProfileResolver
import com.kalpe.app.data.model.AccessRequestStatus
import com.kalpe.app.data.model.AuditLogEntry
import com.kalpe.app.data.model.Company
import com.kalpe.app.data.model.CustomRoleDefinition
import com.kalpe.app.data.model.ErpActionPermission
import com.kalpe.app.data.model.ErpModuleKey
import com.kalpe.app.data.model.ErpUserRole
import com.kalpe.app.data.model.ProjectSecurityHelper
import com.kalpe.app.data.model.RoleOption
import com.kalpe.app.data.model.SharedWorkspace
import com.kalpe.app.data.model.WorkspaceAccessRequest
import com.kalpe.app.data.model.WorkspaceInviteCode
import com.kalpe.app.data.model.WorkspaceMemberCredential
import java.util.Locale
import com.kalpe.app.ui.components.ErpEmptyState
import com.kalpe.app.ui.components.QrLabelDialog
import com.kalpe.app.ui.components.StatusPill
import com.kalpe.app.ui.components.formatTimestamp
import com.kalpe.app.ui.theme.AmberContainer
import com.kalpe.app.ui.theme.AmberTertiary
import com.kalpe.app.ui.theme.CrimsonContainer
import com.kalpe.app.ui.theme.CrimsonDanger
import com.kalpe.app.ui.theme.CyanContainer
import com.kalpe.app.ui.theme.CyanSecondary
import com.kalpe.app.ui.theme.EmeraldContainer
import com.kalpe.app.ui.theme.EmeraldSuccess
import com.kalpe.app.ui.theme.NavyContainer
import com.kalpe.app.ui.theme.NavyPrimary
import com.kalpe.app.viewmodel.ErpWorkspaceSnapshot

/**
 * Dedicated Security, Team, Roles/Permissions & Audit Hub — completely separated from CxP/SENIAT.
 * Strictly isolated to ONLY the active project's members, invite codes, blocklist, and audit logs.
 */
@OptIn(ExperimentalLayoutApi::class, androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun TeamAuditScreen(
    snapshot: ErpWorkspaceSnapshot,
    currentUserId: String,
    activeRoleCode: String,
    activeRoleLabel: String,
    activeWorkspace: SharedWorkspace?,
    activeWorkspaceInviteCodes: List<WorkspaceInviteCode>,
    incomingAccessRequests: List<WorkspaceAccessRequest> = emptyList(),
    memberCredentials: List<WorkspaceMemberCredential> = emptyList(),
    onSelectRoleCode: (String) -> Unit,
    onGenerateOrRotateCompanyInviteCode: (SharedWorkspace, Company, roleCode: String, maxUses: Int, areaPosition: String, label: String) -> Unit = { _, _, _, _, _, _ -> },
    onCreateCustomInviteCode: (SharedWorkspace, code: String, roleCode: String, label: String, maxUses: Int, areaPosition: String, companyId: String, companyName: String) -> Unit,
    onUpdateInviteCode: (WorkspaceInviteCode, roleCode: String, String, String, Int, Boolean) -> Unit,
    onToggleInviteCodeActive: (WorkspaceInviteCode, Boolean) -> Unit,
    onDeleteInviteCode: (String) -> Unit,
    onApproveAccessRequest: (SharedWorkspace, WorkspaceAccessRequest, roleCode: String, username: String, password: String) -> Unit = { _, _, _, _, _ -> },
    onRejectAccessRequest: (WorkspaceAccessRequest, reason: String) -> Unit = { _, _ -> },
    onAssignMemberCredential: (SharedWorkspace, memberUid: String, memberEmail: String, memberName: String, roleCode: String, username: String, password: String) -> Unit = { _, _, _, _, _, _, _ -> },
    onUpdateMemberRole: (SharedWorkspace, memberUid: String, newRoleCode: String) -> Unit,
    onRemoveMember: (SharedWorkspace, memberUid: String) -> Unit,
    onBlockMember: (SharedWorkspace, memberUid: String, memberEmail: String) -> Unit,
    onUnblockUser: (SharedWorkspace, targetUid: String?, targetEmail: String?) -> Unit,
    onUpdateRolePermissions: (SharedWorkspace, roleCode: String, List<String>) -> Unit,
    onSaveCustomRole: (SharedWorkspace, CustomRoleDefinition) -> Unit = { _, _ -> },
    onDeleteCustomRole: (SharedWorkspace, roleCode: String) -> Unit = { _, _ -> },
    onOpenQrScanner: () -> Unit,
    hasMoreAuditHistory: Boolean = false,
    isLoadingMoreAuditHistory: Boolean = false,
    onLoadMoreAuditHistory: () -> Unit = {},
    onRestoreAuditSnapshot: (AuditLogEntry) -> Unit = {},
    onNotify: (String) -> Unit
) {
    val isOwner = activeWorkspace?.isOwner(currentUserId) == true
    val activeCompany = snapshot.activeCompany
    val activeCompanyId = activeCompany?.id.orEmpty()
    val activeCompanyLabel = activeCompany?.shortName?.ifBlank { activeCompany.name } ?: activeWorkspace?.name ?: "EMPRESA"
    val companyShort = activeCompanyLabel
    val enabledProfileModules = remember(activeCompany, activeWorkspace) {
        IndustryProfileResolver.resolveEnabledModules(activeCompany, activeWorkspace)
    }
    val visibleProfileModules = remember(enabledProfileModules) {
        ErpModuleKey.entries.filter { mod ->
            IndustryProfileResolver.isDestinationAllowedByIndustryProfile(mod.code, enabledProfileModules)
        }
    }
    val roleOptions = remember(activeWorkspace) {
        activeWorkspace?.allRoleOptions() ?: ErpUserRole.entries.map {
            RoleOption(it.code, it.label, it.description, isCustom = false)
        }
    }
    val pendingRequestsForWs = remember(incomingAccessRequests, activeWorkspace?.id, activeCompanyId) {
        val wsId = activeWorkspace?.id.orEmpty()
        incomingAccessRequests.filter {
            it.workspaceId == wsId &&
                it.statusEnum() == AccessRequestStatus.PENDIENTE &&
                (activeCompanyId.isBlank() || it.companyId.isBlank() || it.companyId == activeCompanyId)
        }
    }
    val membersForActiveCompany = remember(activeWorkspace, activeCompanyId) {
        val ws = activeWorkspace ?: return@remember emptyList()
        ws.memberUids.filter { uid ->
            uid == ws.ownerUid ||
                activeCompanyId.isBlank() ||
                ws.companyIdForUser(uid).isBlank() ||
                ws.companyIdForUser(uid) == activeCompanyId
        }
    }
    val credsByUid = remember(memberCredentials) {
        memberCredentials.associateBy { it.memberUid }
    }

    var selectedTab by remember { mutableIntStateOf(0) }
    var auditSearch by remember { mutableStateOf("") }
    var showCreateCodeDialog by remember { mutableStateOf(false) }
    var customCodeTargetCompany by remember { mutableStateOf<Company?>(null) }
    var showUnassignedCodes by remember { mutableStateOf(false) }
    var companyCodeTarget by remember { mutableStateOf<Company?>(null) }
    var editingCode by remember { mutableStateOf<WorkspaceInviteCode?>(null) }
    var qrPreviewCode by remember { mutableStateOf<WorkspaceInviteCode?>(null) }
    var blockingTarget by remember { mutableStateOf<Triple<String, String, String>?>(null) }
    var approveTargetRequest by remember { mutableStateOf<WorkspaceAccessRequest?>(null) }
    var rejectTargetRequest by remember { mutableStateOf<WorkspaceAccessRequest?>(null) }
    var credentialTargetMember by remember { mutableStateOf<QuadMemberTarget?>(null) }
    var selectedRoleCodeForMatrix by remember(activeRoleCode) {
        mutableStateOf(
            activeRoleCode.trim().ifBlank { ErpUserRole.GERENCIA.code }
        )
    }
    var showCustomRoleDialog by remember { mutableStateOf(false) }
    var editingCustomRole by remember { mutableStateOf<CustomRoleDefinition?>(null) }
    var deletingCustomRole by remember { mutableStateOf<CustomRoleDefinition?>(null) }
    var selectedAuditEntry by remember { mutableStateOf<AuditLogEntry?>(null) }
    val canRestoreAudit = isOwner || activeRoleCode.equals(ErpUserRole.GERENCIA.code, true) || activeRoleCode.equals(ErpUserRole.ADMINISTRACION.code, true)

    Column(modifier = Modifier.fillMaxSize().testTag("team_audit_screen")) {
        PrimaryTabRow(
            selectedTabIndex = selectedTab,
            modifier = Modifier.spotlightTarget("team_tabs_bar")
        ) {
            Tab(
                selected = selectedTab == 0,
                onClick = { selectedTab = 0 },
                text = { Text("Equipo (${membersForActiveCompany.size.coerceAtLeast(1)})", maxLines = 1, overflow = TextOverflow.Ellipsis) },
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
                    // Active Company & Project Banner (Strictly ONLY the active company)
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
                                        Icon(Icons.Rounded.Security, contentDescription = null, tint = kalpeColors.navy)
                                        Spacer(Modifier.width(8.dp))
                                        Column {
                                            Text(
                                                text = "Empresa activa: $activeCompanyLabel",
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Text(
                                                text = "Proyecto: ${activeWorkspace?.name ?: "Espacio Activo"} • ${membersForActiveCompany.size.coerceAtLeast(1)} miembro(s)",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                    val isPreviewingOtherRole = isOwner && !activeRoleCode.equals(ErpUserRole.GERENCIA.code, ignoreCase = true)
                                    StatusPill(
                                        label = when {
                                            isPreviewingOtherRole -> "PROPIETARIO • Vista: $activeRoleLabel"
                                            isOwner -> "PROPIETARIO"
                                            else -> activeRoleLabel
                                        },
                                        containerColor = if (isPreviewingOtherRole) kalpeColors.warningContainer else kalpeColors.successContainer,
                                        contentColor = if (isPreviewingOtherRole) kalpeColors.warning else kalpeColors.success
                                    )
                                }
                                FilledTonalButton(
                                    onClick = onOpenQrScanner,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("team_scan_qr_button")
                                        .spotlightTarget("team_scan_qr_button")
                                ) {
                                    Icon(Icons.Rounded.QrCodeScanner, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text("Escanear Código QR")
                                }
                            }
                        }
                    }

                    // Incoming Pending Join Requests (Owner / Gerencia approval + 1 username & password)
                    if (activeWorkspace != null && isOwner && pendingRequestsForWs.isNotEmpty()) {
                        item {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = kalpeColors.warningContainer.copy(alpha = 0.45f),
                                border = BorderStroke(1.dp, AmberTertiary.copy(alpha = 0.55f)),
                                modifier = Modifier.fillMaxWidth().testTag("pending_access_requests_section")
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Text(
                                        text = "Solicitudes de Acceso Pendientes (${pendingRequestsForWs.size})",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = kalpeColors.warning
                                    )
                                    Text(
                                        text = "Revisa el correo Google del solicitante, aprueba su ingreso y asígnale 1 usuario y clave exclusivos para este proyecto.",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    pendingRequestsForWs.forEach { req ->
                                        Surface(
                                            shape = RoundedCornerShape(12.dp),
                                            color = MaterialTheme.colorScheme.surface,
                                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Column(
                                                modifier = Modifier.padding(12.dp),
                                                verticalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Column(modifier = Modifier.weight(1f)) {
                                                        Text(
                                                            text = req.applicantName,
                                                            style = MaterialTheme.typography.titleSmall,
                                                            fontWeight = FontWeight.Bold
                                                        )
                                                        Text(
                                                            text = req.applicantEmail.ifBlank { "Sin correo visible" },
                                                            style = MaterialTheme.typography.bodySmall,
                                                            color = kalpeColors.navy,
                                                            fontWeight = FontWeight.Medium
                                                        )
                                                    }
                                                    StatusPill(
                                                        label = activeWorkspace.roleLabelForCode(req.requestedRole),
                                                        containerColor = kalpeColors.slateContainer,
                                                        contentColor = kalpeColors.slate
                                                    )
                                                }
                                                Text(
                                                    text = "Código usado: ${req.inviteCode}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                    Button(
                                                        onClick = { approveTargetRequest = req },
                                                        modifier = Modifier.weight(1f).testTag("approve_request_button_${req.applicantUid}")
                                                    ) {
                                                        Text("Aprobar y Asignar Clave")
                                                    }
                                                    OutlinedButton(
                                                        onClick = { rejectTargetRequest = req },
                                                        modifier = Modifier.testTag("reject_request_button_${req.applicantUid}")
                                                    ) {
                                                        Text("Rechazar", color = kalpeColors.danger)
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Strictly ONLY the Active Company's Unique Irrepeatable Access Code + QR + Scoped History (Owner only)
                    if (isOwner && activeWorkspace != null && activeCompany != null) {
                        val codesForActiveCompany = activeWorkspaceInviteCodes.filter { it.companyId == activeCompany.id }
                        val activeCompanyCode = codesForActiveCompany.firstOrNull { it.active }
                        item(key = "active_company_code_header") {
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = "Código de Acceso — $activeCompanyLabel",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "Exclusivo de ${activeCompany.name}. Las demás empresas permanecen aisladas; cambia de empresa arriba si necesitas gestionar otra.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        item(key = "company_code_${activeCompany.id}") {
                            CompanyAccessCodeCard(
                                company = activeCompany,
                                activeCode = activeCompanyCode,
                                companyCodes = codesForActiveCompany,
                                workspace = activeWorkspace,
                                isOwner = isOwner,
                                onGenerateOrRotate = { companyCodeTarget = activeCompany },
                                onCreateCustomCode = {
                                    customCodeTargetCompany = activeCompany
                                    showCreateCodeDialog = true
                                },
                                onEditCode = { editingCode = it },
                                onShowQr = { qrPreviewCode = it },
                                onToggleCodeActive = { codeDoc, active -> onToggleInviteCodeActive(codeDoc, active) },
                                onDeleteCode = { code -> onDeleteInviteCode(code) }
                            )
                        }
                    }

                    // Only truly unassigned/legacy codes not linked to any company
                    val knownCompanyIds = snapshot.companies.map { it.id }.toSet()
                    val unassignedCodes = activeWorkspaceInviteCodes.filter {
                        it.companyId.isBlank() || it.companyId !in knownCompanyIds
                    }
                    if (activeWorkspace != null && isOwner && unassignedCodes.isNotEmpty()) {
                        item {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 6.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Códigos generales sin empresa (${unassignedCodes.size})",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Text(
                                            text = "Códigos antiguos o generales de '${activeWorkspace.name}'",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    TextButton(
                                        onClick = { showUnassignedCodes = !showUnassignedCodes },
                                        modifier = Modifier.testTag("toggle_unassigned_codes_button")
                                    ) {
                                        Text(if (showUnassignedCodes) "Ocultar" else "Ver")
                                    }
                                }
                            }
                        }
                        if (showUnassignedCodes) {
                            items(unassignedCodes, key = { it.code }) { codeDoc ->
                                InviteCodeCard(
                                    codeDoc = codeDoc,
                                    roleLabel = activeWorkspace.roleLabelForCode(codeDoc.assignedRole),
                                    onEdit = { editingCode = codeDoc },
                                    onShowQr = { qrPreviewCode = codeDoc },
                                    onToggleActive = { onToggleInviteCodeActive(codeDoc, it) },
                                    onDelete = { onDeleteInviteCode(codeDoc.code) }
                                )
                            }
                        }
                    }

                    // Members of Active Company (Owner + members scoped to activeCompanyId)
                    if (activeWorkspace != null) {
                        item {
                            Text(
                                text = "Miembros de $activeCompanyLabel (${membersForActiveCompany.size})",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        items(membersForActiveCompany, key = { it }) { memberUid ->
                            val memberName = activeWorkspace.memberNames[memberUid].orEmpty().ifBlank { "Usuario" }
                            val memberEmail = activeWorkspace.memberEmails[memberUid].orEmpty()
                            val memberRoleCode = activeWorkspace.roleCodeForUser(memberUid)
                            val memberRoleLabel = activeWorkspace.roleLabelForCode(memberRoleCode)
                            val memberIsOwner = memberUid == activeWorkspace.ownerUid
                            val assignedCred = credsByUid[memberUid]
                            MemberRoleCard(
                                memberName = memberName,
                                memberEmail = memberEmail,
                                roleCode = memberRoleCode,
                                roleLabel = memberRoleLabel,
                                roleOptions = roleOptions,
                                assignedUsername = assignedCred?.username,
                                isMemberOwner = memberIsOwner,
                                canManage = isOwner && !memberIsOwner,
                                onChangeRole = { newRoleCode -> onUpdateMemberRole(activeWorkspace, memberUid, newRoleCode) },
                                onAssignCredential = {
                                    credentialTargetMember = QuadMemberTarget(
                                        uid = memberUid,
                                        name = memberName,
                                        email = memberEmail,
                                        roleCode = memberRoleCode,
                                        existingUsername = assignedCred?.username.orEmpty()
                                    )
                                },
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
                                    color = kalpeColors.dangerContainer.copy(alpha = 0.4f),
                                    border = BorderStroke(1.dp, CrimsonDanger.copy(alpha = 0.4f)),
                                    modifier = Modifier.fillMaxWidth().testTag("blocked_users_section")
                                ) {
                                    Column(
                                        modifier = Modifier.padding(14.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(Icons.Rounded.Block, contentDescription = null, tint = kalpeColors.danger, modifier = Modifier.size(18.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text(
                                                text = "Usuarios Bloqueados / Acceso Prohibido",
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = kalpeColors.danger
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

            // TAB 1: ROLES, CUSTOM ROLES CONSTRUCTOR & MODULE ACCESS MATRIX
            1 -> {
                val activeSelectedRole = roleOptions.firstOrNull { it.code.equals(selectedRoleCodeForMatrix, ignoreCase = true) }
                    ?: roleOptions.first()
                val activeCustomDef = activeWorkspace?.customRoleForCode(activeSelectedRole.code)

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
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                        Icon(Icons.Rounded.AdminPanelSettings, contentDescription = null, tint = kalpeColors.navy)
                                        Spacer(Modifier.width(8.dp))
                                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text(
                                            text = "Control de Roles y Permisos",
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = "Configura módulos visibles y acciones o crea tus propios roles.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        StatusPill(
                                            label = if (isOwner) {
                                                "Tu rol actual: PROPIETARIO • $activeRoleLabel"
                                            } else {
                                                "Tu rol actual: $activeRoleLabel"
                                            },
                                            containerColor = if (isOwner) EmeraldContainer else NavyContainer,
                                            contentColor = if (isOwner) EmeraldSuccess else NavyPrimary
                                        )
                                    }
                                    }
                                }

                                if (isOwner && activeWorkspace != null) {
                                    Button(
                                        onClick = {
                                            editingCustomRole = null
                                            showCustomRoleDialog = true
                                        },
                                        modifier = Modifier.fillMaxWidth().testTag("create_custom_role_button")
                                    ) {
                                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Crear Rol Personalizado")
                                    }
                                }

                                Text(
                                    text = "Selecciona el rol cuyos permisos quieres consultar o configurar (no cambia tu rol actual):",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )

                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    roleOptions.forEach { option ->
                                        FilterChip(
                                            selected = activeSelectedRole.code == option.code,
                                            onClick = { selectedRoleCodeForMatrix = option.code },
                                            label = {
                                                Text(if (option.isCustom) "★ ${option.label}" else option.label)
                                            },
                                            modifier = Modifier.testTag("matrix_role_${option.code.lowercase(Locale.ROOT)}")
                                        )
                                    }
                                }

                                HorizontalDivider()
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "${activeSelectedRole.label}: ${activeSelectedRole.description}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = kalpeColors.navy,
                                        fontWeight = FontWeight.Medium,
                                        modifier = Modifier.weight(1f)
                                    )
                                    if (isOwner && activeCustomDef != null) {
                                        Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                            IconButton(onClick = {
                                                editingCustomRole = activeCustomDef
                                                showCustomRoleDialog = true
                                            }) {
                                                Icon(Icons.Rounded.Edit, contentDescription = "Editar rol personalizado", tint = kalpeColors.navy)
                                            }
                                            IconButton(onClick = { deletingCustomRole = activeCustomDef }) {
                                                Icon(Icons.Rounded.Delete, contentDescription = "Eliminar rol personalizado", tint = kalpeColors.danger)
                                            }
                                        }
                                    }
                                }

                                val isGerenciaMatrix = activeSelectedRole.code.equals(ErpUserRole.GERENCIA.code, ignoreCase = true)
                                val currentAllowed = remember(activeWorkspace, activeSelectedRole.code) {
                                    if (isGerenciaMatrix) {
                                        ErpModuleKey.entries.map { it.code }.toSet()
                                    } else {
                                        activeWorkspace?.allowedModuleCodesForRoleCode(activeSelectedRole.code)
                                            ?: ErpUserRole.entries
                                                .firstOrNull { it.code.equals(activeSelectedRole.code, ignoreCase = true) }
                                                ?.defaultModuleCodes()?.toSet()
                                            ?: setOf(ErpModuleKey.DASHBOARD.code)
                                    }
                                }

                                if (isGerenciaMatrix) {
                                    val totalOps = remember(visibleProfileModules) {
                                        com.kalpe.app.data.model.ModulePermissionCatalog.totalOperationsCount(visibleProfileModules)
                                    }
                                    val deptGroups = remember(visibleProfileModules) {
                                        visibleProfileModules.map { it.departmentGroup }.distinct()
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color = EmeraldContainer.copy(alpha = 0.45f),
                                        border = BorderStroke(1.dp, EmeraldSuccess.copy(alpha = 0.35f)),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("gerencia_control_total_card")
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(14.dp),
                                            verticalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            Row(
                                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.VerifiedUser,
                                                    contentDescription = "Control total activo",
                                                    tint = EmeraldSuccess,
                                                    modifier = Modifier.size(26.dp)
                                                )
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        text = "Control Total Activo",
                                                        style = MaterialTheme.typography.titleSmall,
                                                        fontWeight = FontWeight.ExtraBold,
                                                        color = EmeraldSuccess
                                                    )
                                                    Text(
                                                        text = "${visibleProfileModules.size} de ${visibleProfileModules.size} módulos activos • $totalOps operaciones autorizadas sin restricciones.",
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = MaterialTheme.colorScheme.onSurface
                                                    )
                                                }
                                            }
                                            Text(
                                                text = "Por seguridad, Gerencia y el Propietario no muestran interruptores de restricción porque siempre conservan acceso completo (crear, editar, aprobar, pagar, recibir, anular, eliminar, exportar y auditar).",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            FlowRow(
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                verticalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                deptGroups.forEach { dept ->
                                                    StatusPill(
                                                        label = "✓ $dept",
                                                        containerColor = EmeraldContainer.copy(alpha = 0.85f),
                                                        contentColor = EmeraldSuccess
                                                    )
                                                }
                                            }
                                        }
                                    }
                                } else {
                                    var showOtherModules by remember(activeSelectedRole.code) { mutableStateOf(false) }
                                    val coreModules = remember(visibleProfileModules, activeSelectedRole.code, currentAllowed, activeCustomDef) {
                                        visibleProfileModules.filter { mod ->
                                            com.kalpe.app.data.model.ModulePermissionCatalog.isCoreOrEnabledForRole(
                                                roleCode = activeSelectedRole.code,
                                                module = mod,
                                                enabledModuleCodes = currentAllowed,
                                                customDef = activeCustomDef
                                            )
                                        }
                                    }
                                    val otherModules = remember(visibleProfileModules, coreModules) {
                                        val coreSet = coreModules.map { it.code }.toSet()
                                        visibleProfileModules.filter { it.code !in coreSet }
                                    }

                                    Text(
                                        text = "Módulos del cargo y sus acciones (${coreModules.size})",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        coreModules.forEach { mod ->
                                            RoleModulePermissionCard(
                                                mod = mod,
                                                roleCode = activeSelectedRole.code,
                                                isEnabled = mod == ErpModuleKey.DASHBOARD || mod.code in currentAllowed,
                                                isOwner = isOwner,
                                                hasWorkspace = activeWorkspace != null,
                                                activeCustomDef = activeCustomDef,
                                                onToggleModule = { checked ->
                                                    if (activeWorkspace != null) {
                                                        val next = currentAllowed.toMutableSet()
                                                        if (checked) next.add(mod.code) else next.remove(mod.code)
                                                        next.add(ErpModuleKey.DASHBOARD.code)
                                                        if (activeCustomDef != null) {
                                                            onSaveCustomRole(activeWorkspace, activeCustomDef.copy(allowedModules = next.toList().sorted()))
                                                        } else {
                                                            onUpdateRolePermissions(activeWorkspace, activeSelectedRole.code, next.toList())
                                                        }
                                                    }
                                                },
                                                onToggleCustomAction = { action, checked ->
                                                    if (activeWorkspace != null && activeCustomDef != null) {
                                                        val updated = when (action) {
                                                            ErpActionPermission.APPROVE_PURCHASES -> activeCustomDef.copy(canApprovePurchases = checked)
                                                            ErpActionPermission.RECEIVE_PURCHASES -> activeCustomDef.copy(canReceivePurchases = checked)
                                                            ErpActionPermission.PAY_INVOICES -> activeCustomDef.copy(canPayInvoices = checked)
                                                            ErpActionPermission.VOID_NOTES -> activeCustomDef.copy(canVoidNotes = checked)
                                                            ErpActionPermission.MANAGE_CATALOGS -> activeCustomDef.copy(canManageCatalogs = checked)
                                                            ErpActionPermission.MANAGE_MAINTENANCE -> activeCustomDef.copy(canManageMaintenance = checked)
                                                            ErpActionPermission.MANAGE_QUOTES -> activeCustomDef.copy(canManageQuotes = checked)
                                                            ErpActionPermission.MANAGE_SALES -> activeCustomDef.copy(canManageSales = checked)
                                                            ErpActionPermission.EXPORT_DATA -> activeCustomDef.copy(canExportData = checked)
                                                        }
                                                        onSaveCustomRole(activeWorkspace, updated)
                                                    }
                                                }
                                            )
                                        }
                                    }

                                    if (otherModules.isNotEmpty()) {
                                        OutlinedButton(
                                            onClick = { showOtherModules = !showOtherModules },
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("toggle_other_modules_button")
                                        ) {
                                            Icon(
                                                imageVector = if (showOtherModules) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(Modifier.width(6.dp))
                                            Text(
                                                if (showOtherModules) "Ocultar otros módulos del ERP"
                                                else "Ver / habilitar otros módulos del ERP (${otherModules.size})"
                                            )
                                        }
                                        AnimatedVisibility(visible = showOtherModules) {
                                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                                otherModules.forEach { mod ->
                                                    RoleModulePermissionCard(
                                                        mod = mod,
                                                        roleCode = activeSelectedRole.code,
                                                        isEnabled = mod.code in currentAllowed,
                                                        isOwner = isOwner,
                                                        hasWorkspace = activeWorkspace != null,
                                                        activeCustomDef = activeCustomDef,
                                                        onToggleModule = { checked ->
                                                            if (activeWorkspace != null) {
                                                                val next = currentAllowed.toMutableSet()
                                                                if (checked) next.add(mod.code) else next.remove(mod.code)
                                                                next.add(ErpModuleKey.DASHBOARD.code)
                                                                if (activeCustomDef != null) {
                                                                    onSaveCustomRole(activeWorkspace, activeCustomDef.copy(allowedModules = next.toList().sorted()))
                                                                } else {
                                                                    onUpdateRolePermissions(activeWorkspace, activeSelectedRole.code, next.toList())
                                                                }
                                                            }
                                                        },
                                                        onToggleCustomAction = { action, checked ->
                                                            if (activeWorkspace != null && activeCustomDef != null) {
                                                                val updated = when (action) {
                                                                    ErpActionPermission.APPROVE_PURCHASES -> activeCustomDef.copy(canApprovePurchases = checked)
                                                                    ErpActionPermission.RECEIVE_PURCHASES -> activeCustomDef.copy(canReceivePurchases = checked)
                                                                    ErpActionPermission.PAY_INVOICES -> activeCustomDef.copy(canPayInvoices = checked)
                                                                    ErpActionPermission.VOID_NOTES -> activeCustomDef.copy(canVoidNotes = checked)
                                                                    ErpActionPermission.MANAGE_CATALOGS -> activeCustomDef.copy(canManageCatalogs = checked)
                                                                    ErpActionPermission.MANAGE_MAINTENANCE -> activeCustomDef.copy(canManageMaintenance = checked)
                                                                    ErpActionPermission.MANAGE_QUOTES -> activeCustomDef.copy(canManageQuotes = checked)
                                                                    ErpActionPermission.MANAGE_SALES -> activeCustomDef.copy(canManageSales = checked)
                                                                    ErpActionPermission.EXPORT_DATA -> activeCustomDef.copy(canExportData = checked)
                                                                }
                                                                onSaveCustomRole(activeWorkspace, updated)
                                                            }
                                                        }
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Collapsible role preview selector for Owner (hidden by default unless simulating another role)
                    if (isOwner) {
                        val isSimulatingOther = !activeRoleCode.equals(ErpUserRole.GERENCIA.code, ignoreCase = true)
                        item {
                            var showRolePreview by remember { mutableStateOf(isSimulatingOther) }
                            ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { showRolePreview = !showRolePreview }
                                            .padding(vertical = 4.dp)
                                            .testTag("toggle_owner_role_preview"),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = if (isSimulatingOther) "Simulando vista: $activeRoleLabel" else "Probar vista de otro cargo",
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Text(
                                                text = "Opcional: observa qué ve otro puesto sin perder tu acceso total.",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Icon(
                                            imageVector = if (showRolePreview) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                            contentDescription = if (showRolePreview) "Ocultar vista previa" else "Mostrar vista previa"
                                        )
                                    }
                                    if (isSimulatingOther) {
                                        FilledTonalButton(
                                            onClick = {
                                                onSelectRoleCode(ErpUserRole.GERENCIA.code)
                                                showRolePreview = false
                                            },
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("return_to_gerencia_button")
                                        ) {
                                            Text("Volver a vista Gerencia General")
                                        }
                                    }
                                    AnimatedVisibility(visible = showRolePreview) {
                                        FlowRow(
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            verticalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            roleOptions.forEach { option ->
                                                FilterChip(
                                                    selected = activeRoleCode.equals(option.code, ignoreCase = true),
                                                    onClick = { onSelectRoleCode(option.code) },
                                                    label = { Text(option.label) },
                                                    modifier = Modifier.testTag("preview_role_${option.code.lowercase(Locale.ROOT)}")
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
                            Icon(Icons.Rounded.HistoryEdu, contentDescription = null, tint = kalpeColors.slate)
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
                                subtitle = "Aprobaciones, ediciones de Gerencia, pagos de Cuentas por Pagar y anulaciones se registran automáticamente aquí."
                            )
                        }
                    } else {
                        items(filteredLogs, key = { it.id }) { entry ->
                            TeamAuditLogCard(
                                entry = entry,
                                onClick = { selectedAuditEntry = entry }
                            )
                        }
                        if (hasMoreAuditHistory || isLoadingMoreAuditHistory) {
                            item(key = "audit_load_more_footer") {
                                OutlinedButton(
                                    onClick = onLoadMoreAuditHistory,
                                    enabled = !isLoadingMoreAuditHistory,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 6.dp)
                                        .testTag("audit_load_more_button")
                                ) {
                                    if (isLoadingMoreAuditHistory) {
                                        androidx.compose.material3.CircularProgressIndicator(
                                            modifier = Modifier.size(18.dp),
                                            strokeWidth = 2.dp
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        Text("Cargando registros de auditoría...")
                                    } else {
                                        Text("Cargar 40 eventos anteriores")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    selectedAuditEntry?.let { entry ->
        AuditSnapshotDetailDialog(
            entry = entry,
            canRestorePermission = canRestoreAudit,
            onRestore = onRestoreAuditSnapshot,
            onDismiss = { selectedAuditEntry = null }
        )
    }

    // Generate / Rotate Unique Company Access Code Dialog
    val targetCompany = companyCodeTarget
    if (targetCompany != null && activeWorkspace != null) {
        val hasExisting = activeWorkspaceInviteCodes.any { it.active && it.companyId == targetCompany.id }
        CompanyUniqueCodeDialog(
            company = targetCompany,
            roleOptions = roleOptions,
            hasExistingCode = hasExisting,
            onDismiss = { companyCodeTarget = null },
            onConfirm = { roleCode, maxUses, areaPosition, label ->
                onGenerateOrRotateCompanyInviteCode(activeWorkspace, targetCompany, roleCode, maxUses, areaPosition, label)
                companyCodeTarget = null
            }
        )
    }

    // Create / Edit Custom Role Dialog
    if (showCustomRoleDialog && activeWorkspace != null) {
        CustomRoleConstructorDialog(
            existing = editingCustomRole,
            availableModules = visibleProfileModules,
            onDismiss = {
                showCustomRoleDialog = false
                editingCustomRole = null
            },
            onSave = { roleDef ->
                onSaveCustomRole(activeWorkspace, roleDef)
                selectedRoleCodeForMatrix = roleDef.code
                showCustomRoleDialog = false
                editingCustomRole = null
            }
        )
    }

    deletingCustomRole?.let { target ->
        if (activeWorkspace != null) {
            AlertDialog(
                onDismissRequest = { deletingCustomRole = null },
                title = { Text("Eliminar Rol «${target.label}»") },
                text = { Text("Los miembros con este rol volverán al rol de Almacén hasta que les asignes otro rol.") },
                confirmButton = {
                    Button(
                        onClick = {
                            onDeleteCustomRole(activeWorkspace, target.code)
                            if (selectedRoleCodeForMatrix == target.code) {
                                selectedRoleCodeForMatrix = ErpUserRole.GERENCIA.code
                            }
                            deletingCustomRole = null
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = CrimsonDanger)
                    ) { Text("Eliminar") }
                },
                dismissButton = { TextButton(onClick = { deletingCustomRole = null }) { Text("Cancelar") } }
            )
        }
    }

    // Create Invite Code Dialog (scoped to selected company card)
    if (showCreateCodeDialog && activeWorkspace != null) {
        val targetComp = customCodeTargetCompany ?: snapshot.activeCompany
        InviteCodeEditorDialog(
            existing = null,
            workspaceName = targetComp?.shortName?.ifBlank { targetComp.name } ?: activeWorkspace.name,
            roleOptions = roleOptions,
            defaultCompany = targetComp,
            onDismiss = {
                showCreateCodeDialog = false
                customCodeTargetCompany = null
            },
            onConfirmCreate = { code, roleCode, label, areaPos, maxUses, compId, compName ->
                onCreateCustomInviteCode(activeWorkspace, code, roleCode, label, maxUses, areaPos, compId, compName)
                showCreateCodeDialog = false
                customCodeTargetCompany = null
            },
            onConfirmUpdate = { _, _, _, _, _, _ -> }
        )
    }

    // Edit Existing Invite Code Dialog
    editingCode?.let { target ->
        InviteCodeEditorDialog(
            existing = target,
            workspaceName = activeWorkspace?.name ?: target.workspaceName,
            roleOptions = roleOptions,
            defaultCompany = snapshot.companies.firstOrNull { it.id == target.companyId },
            onDismiss = { editingCode = null },
            onConfirmCreate = { _, _, _, _, _, _, _ -> },
            onConfirmUpdate = { codeDoc, roleCode, label, areaPos, maxUses, active ->
                onUpdateInviteCode(codeDoc, roleCode, label, areaPos, maxUses, active)
                editingCode = null
            }
        )
    }

    // QR Preview
    qrPreviewCode?.let { codeDoc ->
        val roleTitle = activeWorkspace?.roleLabelForCode(codeDoc.assignedRole) ?: codeDoc.roleEnum().label
        QrLabelDialog(
            title = "Invitación ($roleTitle)",
            subtitle = "${codeDoc.companyName.ifBlank { codeDoc.workspaceName }} • ${codeDoc.areaPosition.ifBlank { codeDoc.label }} • Usos ${codeDoc.usedCount}/${codeDoc.maxUses}",
            displayCode = codeDoc.code,
            qrPayload = codeDoc.qrPayload(),
            companyShortName = codeDoc.companyName.ifBlank { companyShort },
            onCopied = onNotify,
            onDismiss = { qrPreviewCode = null }
        )
    }

    // Confirm Block User Dialog
    blockingTarget?.let { (uid, name, email) ->
        AlertDialog(
            onDismissRequest = { blockingTarget = null },
            icon = { Icon(Icons.Rounded.Block, contentDescription = null, tint = kalpeColors.danger) },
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

    // Approve Request + Assign 1 Username & Password
    approveTargetRequest?.let { req ->
        val ws = activeWorkspace
        if (ws != null) {
            AssignMemberCredentialDialog(
                title = "Aprobar Ingreso y Asignar Acceso",
                targetName = req.applicantName,
                targetEmail = req.applicantEmail,
                initialRoleCode = req.requestedRole.ifBlank { ErpUserRole.ALMACEN.code },
                roleOptions = roleOptions,
                initialUsername = ProjectSecurityHelper.normalizeUsername(
                    req.applicantEmail.substringBefore("@").ifBlank { req.applicantName }
                ),
                confirmLabel = "Aprobar y Crear Clave",
                onDismiss = { approveTargetRequest = null },
                onConfirm = { chosenRoleCode, username, password ->
                    onApproveAccessRequest(ws, req, chosenRoleCode, username, password)
                    approveTargetRequest = null
                }
            )
        }
    }

    // Assign / Reset Username & Password for Existing Member
    credentialTargetMember?.let { member ->
        val ws = activeWorkspace
        if (ws != null) {
            AssignMemberCredentialDialog(
                title = "Usuario y Clave del Miembro",
                targetName = member.name,
                targetEmail = member.email,
                initialRoleCode = member.roleCode,
                roleOptions = roleOptions,
                initialUsername = member.existingUsername.ifBlank {
                    ProjectSecurityHelper.normalizeUsername(member.email.substringBefore("@").ifBlank { member.name })
                },
                confirmLabel = "Guardar Credencial",
                onDismiss = { credentialTargetMember = null },
                onConfirm = { chosenRoleCode, username, password ->
                    onAssignMemberCredential(
                        ws,
                        member.uid,
                        member.email,
                        member.name,
                        chosenRoleCode,
                        username,
                        password
                    )
                    credentialTargetMember = null
                }
            )
        }
    }

    // Reject Access Request Dialog
    rejectTargetRequest?.let { req ->
        var reason by remember(req.id) { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { rejectTargetRequest = null },
            title = { Text("Rechazar Solicitud") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "${req.applicantName} (${req.applicantEmail.ifBlank { "sin correo" }}) no será agregado al proyecto.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedTextField(
                        value = reason,
                        onValueChange = { reason = it },
                        label = { Text("Motivo (opcional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onRejectAccessRequest(req, reason)
                        rejectTargetRequest = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonDanger)
                ) {
                    Text("Rechazar")
                }
            },
            dismissButton = {
                TextButton(onClick = { rejectTargetRequest = null }) { Text("Cancelar") }
            }
        )
    }
}

@Composable
private fun InviteCodeCard(
    codeDoc: WorkspaceInviteCode,
    roleLabel: String,
    onEdit: () -> Unit,
    onShowQr: () -> Unit,
    onToggleActive: (Boolean) -> Unit,
    onDelete: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, if (codeDoc.active) kalpeColors.success.copy(alpha = 0.45f) else MaterialTheme.colorScheme.outlineVariant),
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
                    Text(codeDoc.code, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.ExtraBold, color = kalpeColors.navy)
                    Text(
                        text = "Rol: $roleLabel • Cupos: ${codeDoc.usedCount}/${codeDoc.maxUses}",
                        style = MaterialTheme.typography.bodySmall
                    )
                    val extra = listOf(codeDoc.companyName, codeDoc.areaPosition, codeDoc.label).filter { it.isNotBlank() }.joinToString(" • ")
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
                    Icon(Icons.Rounded.Delete, contentDescription = "Eliminar código ${codeDoc.code}", tint = kalpeColors.danger)
                }
            }
        }
    }
}

private data class QuadMemberTarget(
    val uid: String,
    val name: String,
    val email: String,
    val roleCode: String,
    val existingUsername: String
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AssignMemberCredentialDialog(
    title: String,
    targetName: String,
    targetEmail: String,
    initialRoleCode: String,
    roleOptions: List<RoleOption>,
    initialUsername: String,
    confirmLabel: String,
    onDismiss: () -> Unit,
    onConfirm: (roleCode: String, username: String, password: String) -> Unit
) {
    var selectedRoleCode by remember { mutableStateOf(initialRoleCode) }
    var username by remember { mutableStateOf(initialUsername) }
    var password by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "$targetName (${targetEmail.ifBlank { "sin correo" }})",
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold,
                    color = kalpeColors.navy
                )
                Text("Rol dentro del proyecto:", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    roleOptions.forEach { option ->
                        FilterChip(
                            selected = selectedRoleCode.equals(option.code, ignoreCase = true),
                            onClick = { selectedRoleCode = option.code },
                            label = { Text(option.label) }
                        )
                    }
                }
                OutlinedTextField(
                    value = username,
                    onValueChange = {
                        username = it.lowercase(Locale.ROOT)
                        errorMsg = null
                    },
                    label = { Text("Usuario único asignado *") },
                    placeholder = { Text("ejemplo: maria.administracion") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("assign_member_username_input")
                )
                OutlinedTextField(
                    value = password,
                    onValueChange = {
                        password = it
                        errorMsg = null
                    },
                    label = { Text("Clave asignada (4 a 32 caracteres) *") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("assign_member_password_input")
                )
                OutlinedTextField(
                    value = confirmPassword,
                    onValueChange = {
                        confirmPassword = it
                        errorMsg = null
                    },
                    label = { Text("Confirmar clave *") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("assign_member_confirm_password_input")
                )
                errorMsg?.let { Text(it, color = kalpeColors.danger, style = MaterialTheme.typography.labelSmall) }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val cleanUser = ProjectSecurityHelper.normalizeUsername(username)
                    when {
                        !ProjectSecurityHelper.isValidUsername(cleanUser) ->
                            errorMsg = "El usuario debe tener entre 3 y 32 caracteres (minúsculas, números, punto o guion)."
                        !ProjectSecurityHelper.isValidPassword(password) ->
                            errorMsg = "La clave debe tener entre 4 y 32 caracteres."
                        password != confirmPassword ->
                            errorMsg = "Las claves no coinciden."
                        else -> onConfirm(selectedRoleCode, cleanUser, password)
                    }
                },
                modifier = Modifier.testTag("confirm_assign_member_credential_button")
            ) {
                Text(confirmLabel)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar") }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MemberRoleCard(
    memberName: String,
    memberEmail: String,
    roleCode: String,
    roleLabel: String,
    roleOptions: List<RoleOption>,
    assignedUsername: String?,
    isMemberOwner: Boolean,
    canManage: Boolean,
    onChangeRole: (String) -> Unit,
    onAssignCredential: () -> Unit,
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
                    if (!isMemberOwner) {
                        Text(
                            text = if (!assignedUsername.isNullOrBlank()) {
                                "Acceso asignado: @$assignedUsername"
                            } else {
                                "Sin usuario y clave asignado"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = if (!assignedUsername.isNullOrBlank()) EmeraldSuccess else AmberTertiary,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
                StatusPill(label = roleLabel, containerColor = kalpeColors.navyContainer, contentColor = kalpeColors.navy)
            }
            if (canManage) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    roleOptions.forEach { option ->
                        FilterChip(
                            selected = roleCode.equals(option.code, ignoreCase = true),
                            onClick = { if (!roleCode.equals(option.code, ignoreCase = true)) onChangeRole(option.code) },
                            label = { Text(option.label) }
                        )
                    }
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilledTonalButton(onClick = onAssignCredential) {
                        Text(if (assignedUsername.isNullOrBlank()) "Asignar Usuario y Clave" else "Cambiar Clave (@$assignedUsername)")
                    }
                    OutlinedButton(onClick = onRemove) {
                        Text("Remover")
                    }
                    FilledTonalButton(
                        onClick = onBlock,
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = kalpeColors.dangerContainer,
                            contentColor = kalpeColors.danger
                        )
                    ) {
                        Icon(Icons.Rounded.Block, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Bloquear")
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
    roleOptions: List<RoleOption>,
    defaultCompany: Company?,
    onDismiss: () -> Unit,
    onConfirmCreate: (code: String, roleCode: String, label: String, areaPosition: String, maxUses: Int, companyId: String, companyName: String) -> Unit,
    onConfirmUpdate: (codeDoc: WorkspaceInviteCode, roleCode: String, label: String, areaPosition: String, maxUses: Int, active: Boolean) -> Unit
) {
    var code by remember { mutableStateOf(existing?.code ?: "") }
    var selectedRoleCode by remember { mutableStateOf(existing?.assignedRole?.ifBlank { ErpUserRole.ALMACEN.code } ?: ErpUserRole.ALMACEN.code) }
    var areaPosition by remember { mutableStateOf(existing?.areaPosition ?: "") }
    var label by remember { mutableStateOf(existing?.label ?: "") }
    var maxUsesText by remember { mutableStateOf((existing?.maxUses ?: 5).toString()) }
    var active by remember { mutableStateOf(existing?.active ?: true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Código Personalizado ($workspaceName)" else "Editar Código ${existing.code}") },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = code,
                    onValueChange = { code = it.uppercase(Locale.ROOT) },
                    enabled = existing == null,
                    label = { Text("Código (4 a 32 caracteres)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("invite_code_input")
                )
                Text("Rol asignado:", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    roleOptions.forEach { option ->
                        FilterChip(
                            selected = selectedRoleCode.equals(option.code, ignoreCase = true),
                            onClick = { selectedRoleCode = option.code },
                            label = { Text(option.label) }
                        )
                    }
                }
                OutlinedTextField(
                    value = areaPosition,
                    onValueChange = { areaPosition = it },
                    label = { Text("Área o Cargo (ejemplo: Analista de Nómina)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("invite_area_position_input")
                )
                OutlinedTextField(
                    value = label,
                    onValueChange = { label = it },
                    label = { Text("Nota o Descripción (opcional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = maxUsesText,
                    onValueChange = { maxUsesText = it.filter { ch -> ch.isDigit() } },
                    label = { Text("Cantidad máxima de personas (1 a 500)") },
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
                        onConfirmCreate(
                            code,
                            selectedRoleCode,
                            label,
                            areaPosition,
                            maxUses,
                            defaultCompany?.id.orEmpty(),
                            defaultCompany?.shortName.orEmpty()
                        )
                    } else {
                        onConfirmUpdate(existing, selectedRoleCode, label, areaPosition, maxUses, active)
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
private fun TeamAuditLogCard(
    entry: AuditLogEntry,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = 1.dp,
            color = if (entry.canRestore()) MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
            else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("audit_log_card_${entry.id}")
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    StatusPill(
                        label = entry.module.replace('_', ' '),
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    Text(
                        text = entry.action.replace('_', ' '),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                StatusPill(
                    label = entry.roleEnum().label,
                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                text = entry.summary,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Referencia: ${entry.documentRef.ifBlank { "-" }} • ${entry.actorName} • ${formatTimestamp(entry.createdAt)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                if (entry.isRestored()) {
                    StatusPill(label = "Restaurado", containerColor = kalpeColors.successContainer, contentColor = kalpeColors.success)
                } else if (entry.canRestore()) {
                    StatusPill(
                        label = "Ver / Restaurar",
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                } else if (entry.hasSnapshot()) {
                    StatusPill(
                        label = "Ver detalle",
                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun RoleModulePermissionCard(
    mod: ErpModuleKey,
    roleCode: String,
    isEnabled: Boolean,
    isOwner: Boolean,
    hasWorkspace: Boolean,
    activeCustomDef: CustomRoleDefinition?,
    onToggleModule: (Boolean) -> Unit,
    onToggleCustomAction: (ErpActionPermission, Boolean) -> Unit
) {
    val group = remember(mod) {
        com.kalpe.app.data.model.ModulePermissionCatalog.groupFor(mod)
    }
    val modKey = mod.code.lowercase(Locale.ROOT)
    val isLockedDashboard = mod == ErpModuleKey.DASHBOARD

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (isEnabled) {
            EmeraldContainer.copy(alpha = 0.22f)
        } else {
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
        },
        border = BorderStroke(
            width = 1.dp,
            color = if (isEnabled) {
                EmeraldSuccess.copy(alpha = 0.38f)
            } else {
                MaterialTheme.colorScheme.outlineVariant
            }
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("role_module_card_$modKey")
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                    Text(
                        text = mod.label,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = if (isLockedDashboard) "${mod.departmentGroup} • Base obligatoria" else mod.departmentGroup,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = isEnabled,
                    enabled = isOwner && hasWorkspace && !isLockedDashboard,
                    onCheckedChange = onToggleModule,
                    modifier = Modifier.testTag("perm_switch_$modKey")
                )
            }

            AnimatedVisibility(visible = isEnabled && group.operations.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                    group.operations.forEach { op ->
                        val isGranted = op.isGrantedFor(roleCode, false, isEnabled, activeCustomDef)
                        val configurable = op.configurableAction
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 2.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                Text(
                                    text = op.label,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = op.detail,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (activeCustomDef != null && configurable != null) {
                                Switch(
                                    checked = isGranted,
                                    enabled = isOwner && hasWorkspace,
                                    onCheckedChange = { checked -> onToggleCustomAction(configurable, checked) },
                                    modifier = Modifier.testTag("role_mod_action_${modKey}_${op.id}")
                                )
                            } else {
                                StatusPill(
                                    label = if (isGranted) "Permitido" else "Bloqueado",
                                    containerColor = if (isGranted) {
                                        EmeraldContainer.copy(alpha = 0.85f)
                                    } else {
                                        MaterialTheme.colorScheme.surfaceVariant
                                    },
                                    contentColor = if (isGranted) {
                                        EmeraldSuccess
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

