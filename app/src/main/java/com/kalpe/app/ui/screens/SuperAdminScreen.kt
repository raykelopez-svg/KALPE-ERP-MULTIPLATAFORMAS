package com.kalpe.app.ui.screens

import com.kalpe.app.ui.theme.kalpeColors
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.WorkspacePremium
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.kalpe.app.data.firebase.KalpeCloudFunctionsClient
import com.kalpe.app.data.firebase.PlatformOverviewResult
import com.kalpe.app.data.firebase.PlatformVendorSummary
import com.kalpe.app.data.firebase.PlatformWorkspaceSummary
import com.kalpe.app.ui.components.StatusPill
import com.kalpe.app.ui.theme.AmberContainer
import com.kalpe.app.ui.theme.AmberTertiary
import com.kalpe.app.ui.theme.CrimsonContainer
import com.kalpe.app.ui.theme.CrimsonDanger
import com.kalpe.app.ui.theme.CyanContainer
import com.kalpe.app.ui.theme.CyanSecondary
import com.kalpe.app.ui.theme.EmeraldContainer
import com.kalpe.app.ui.theme.EmeraldSuccess
import com.kalpe.app.ui.theme.JetBrainsMonoFont
import com.kalpe.app.ui.theme.NavyContainer
import com.kalpe.app.ui.theme.NavyPrimary
import kotlinx.coroutines.launch
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SuperAdminScreen(
    onNavigateBack: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    var overview by remember { mutableStateOf<PlatformOverviewResult?>(null) }
    var isLoading by remember { mutableStateOf(true) }
    var isMutating by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var selectedTab by remember { mutableIntStateOf(0) }
    var vendorFilter by remember { mutableStateOf("TODOS") }
    var verifyDialogTarget by remember { mutableStateOf<Pair<PlatformVendorSummary, String>?>(null) }
    var verifyReason by remember { mutableStateOf("") }
    var planDialogTarget by remember { mutableStateOf<Triple<String, String, String>?>(null) } // (id, type, name)
    var selectedPlanTier by remember { mutableStateOf("PRO") }

    fun refreshOverview() {
        scope.launch {
            isLoading = true
            errorMessage = null
            val res = KalpeCloudFunctionsClient.getPlatformOverview()
            isLoading = false
            res.onSuccess { overview = it }
                .onFailure {
                    errorMessage = it.localizedMessage
                        ?: "No se pudo consultar el panel Super-Admin. Verifica el despliegue de Cloud Functions y tu claim kalpeSuperAdmin."
                }
        }
    }

    LaunchedEffect(Unit) {
        refreshOverview()
    }

    BackHandler(enabled = !isMutating) {
        onNavigateBack()
    }

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.AdminPanelSettings,
                            contentDescription = null,
                            tint = kalpeColors.navy,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Column {
                            Text(
                                text = "Super-Admin Kálpe",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Verificación de proveedores y planes SaaS",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = onNavigateBack,
                        enabled = !isMutating,
                        modifier = Modifier.testTag("super_admin_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Volver"
                        )
                    }
                },
                actions = {
                    IconButton(
                        onClick = { refreshOverview() },
                        enabled = !isLoading && !isMutating,
                        modifier = Modifier.testTag("super_admin_refresh_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "Actualizar métricas"
                        )
                    }
                }
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 720.dp)
            ) {
                if (isLoading && overview == null) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = kalpeColors.slate)
                    }
                } else if (errorMessage != null && overview == null) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                            Column(
                                modifier = Modifier.padding(20.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Shield,
                                    contentDescription = null,
                                    tint = kalpeColors.danger,
                                    modifier = Modifier.size(36.dp)
                                )
                                Text(
                                    text = "Error cargando consola Super-Admin",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = errorMessage.orEmpty(),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Button(
                                    onClick = { refreshOverview() },
                                    modifier = Modifier.testTag("super_admin_retry_button")
                                ) {
                                    Text("Reintentar")
                                }
                            }
                        }
                    }
                } else {
                    val data = overview ?: PlatformOverviewResult()
                    FlowRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        StatusPill(
                            label = "${data.totalWorkspaces} Espacios",
                            containerColor = kalpeColors.navyContainer,
                            contentColor = kalpeColors.navy
                        )
                        StatusPill(
                            label = "${data.verifiedVendors}/${data.totalVendors} Prov. Verificados",
                            containerColor = kalpeColors.successContainer,
                            contentColor = kalpeColors.success
                        )
                        StatusPill(
                            label = "${data.pendingVendors} Pendientes",
                            containerColor = kalpeColors.warningContainer,
                            contentColor = kalpeColors.warning
                        )
                        StatusPill(
                            label = "${data.totalMarketOrders} Órdenes B2B",
                            containerColor = kalpeColors.slateContainer,
                            contentColor = kalpeColors.slate
                        )
                        if (data.bcvRate > 0.0) {
                            StatusPill(
                                label = "BCV Bs. ${String.format(Locale.US, "%.2f", data.bcvRate)}",
                                containerColor = kalpeColors.navyContainer,
                                contentColor = kalpeColors.navy
                            )
                        }
                    }

                    TabRow(selectedTabIndex = selectedTab) {
                        Tab(
                            selected = selectedTab == 0,
                            onClick = { selectedTab = 0 },
                            text = { Text("Proveedores (${data.vendors.size})") },
                            modifier = Modifier.testTag("super_admin_tab_vendors")
                        )
                        Tab(
                            selected = selectedTab == 1,
                            onClick = { selectedTab = 1 },
                            text = { Text("Espacios SaaS (${data.workspaces.size})") },
                            modifier = Modifier.testTag("super_admin_tab_workspaces")
                        )
                    }

                    if (selectedTab == 0) {
                        FlowRow(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf("TODOS", "PENDIENTE", "VERIFICADO", "SUSPENDIDO").forEach { filter ->
                                FilterChip(
                                    selected = vendorFilter == filter,
                                    onClick = { vendorFilter = filter },
                                    label = { Text(filter) }
                                )
                            }
                        }

                        val filteredVendors = data.vendors.filter {
                            vendorFilter == "TODOS" || it.verifiedStatus == vendorFilter
                        }

                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            items(filteredVendors, key = { it.id }) { vendor ->
                                SuperAdminVendorCard(
                                    vendor = vendor,
                                    enabled = !isMutating,
                                    onChangeStatus = { targetStatus ->
                                        verifyReason = ""
                                        verifyDialogTarget = vendor to targetStatus
                                    },
                                    onChangePlan = {
                                        selectedPlanTier = vendor.planTier
                                        planDialogTarget = Triple(vendor.id, "VENDOR", vendor.companyName)
                                    }
                                )
                            }
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            items(data.workspaces, key = { it.id }) { ws ->
                                SuperAdminWorkspaceCard(
                                    workspace = ws,
                                    enabled = !isMutating,
                                    onChangePlan = {
                                        selectedPlanTier = ws.planTier
                                        planDialogTarget = Triple(ws.id, "WORKSPACE", ws.name)
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    val verifyPair = verifyDialogTarget
    if (verifyPair != null) {
        val (vendor, nextStatus) = verifyPair
        AlertDialog(
            onDismissRequest = { if (!isMutating) verifyDialogTarget = null },
            title = { Text("Cambiar estado a $nextStatus") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "${vendor.companyName} (${vendor.rif}) pasará a estado $nextStatus y su Trust Score se recalculará automáticamente.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedTextField(
                        value = verifyReason,
                        onValueChange = { verifyReason = it },
                        label = { Text("Motivo de auditoría (opcional)") },
                        maxLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        isMutating = true
                        scope.launch {
                            val res = KalpeCloudFunctionsClient.adminVerifyVendor(
                                vendorId = vendor.id,
                                status = nextStatus,
                                reason = verifyReason
                            )
                            isMutating = false
                            verifyDialogTarget = null
                            res.onSuccess { score ->
                                snackbarHostState.showSnackbar("Proveedor actualizado a $nextStatus (Trust Score: $score).")
                                refreshOverview()
                            }.onFailure {
                                snackbarHostState.showSnackbar(it.localizedMessage ?: "Error actualizando proveedor.")
                            }
                        }
                    },
                    enabled = !isMutating,
                    colors = if (nextStatus == "SUSPENDIDO") {
                        ButtonDefaults.buttonColors(containerColor = CrimsonDanger)
                    } else {
                        ButtonDefaults.buttonColors()
                    },
                    modifier = Modifier.testTag("super_admin_confirm_verify_button")
                ) {
                    Text("Confirmar")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { verifyDialogTarget = null },
                    enabled = !isMutating
                ) {
                    Text("Cancelar")
                }
            }
        )
    }

    val planTarget = planDialogTarget
    if (planTarget != null) {
        val (targetId, targetType, displayName) = planTarget
        AlertDialog(
            onDismissRequest = { if (!isMutating) planDialogTarget = null },
            title = { Text("Asignar Plan SaaS") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Selecciona el nivel comercial para $displayName:",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("FREE", "PRO", "ENTERPRISE").forEach { tier ->
                            FilterChip(
                                selected = selectedPlanTier == tier,
                                onClick = { selectedPlanTier = tier },
                                label = { Text(tier) }
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        isMutating = true
                        scope.launch {
                            val res = KalpeCloudFunctionsClient.adminSetPlanTier(
                                targetId = targetId,
                                targetType = targetType,
                                planTier = selectedPlanTier
                            )
                            isMutating = false
                            planDialogTarget = null
                            res.onSuccess {
                                snackbarHostState.showSnackbar("Plan actualizado a $selectedPlanTier.")
                                refreshOverview()
                            }.onFailure {
                                snackbarHostState.showSnackbar(it.localizedMessage ?: "Error asignando plan.")
                            }
                        }
                    },
                    enabled = !isMutating,
                    modifier = Modifier.testTag("super_admin_confirm_plan_button")
                ) {
                    Text("Guardar Plan")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { planDialogTarget = null },
                    enabled = !isMutating
                ) {
                    Text("Cancelar")
                }
            }
        )
    }
}

@Composable
private fun SuperAdminVendorCard(
    vendor: PlatformVendorSummary,
    enabled: Boolean,
    onChangeStatus: (String) -> Unit,
    onChangePlan: () -> Unit
) {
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
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = vendor.companyName,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "${vendor.rif} • Trust ${vendor.trustScore}/1000 • ${vendor.completedOrdersCount} órdenes",
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = JetBrainsMonoFont,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                StatusPill(
                    label = vendor.verifiedStatus,
                    containerColor = when (vendor.verifiedStatus) {
                        "VERIFICADO" -> EmeraldContainer
                        "SUSPENDIDO" -> CrimsonContainer
                        else -> AmberContainer
                    },
                    contentColor = when (vendor.verifiedStatus) {
                        "VERIFICADO" -> EmeraldSuccess
                        "SUSPENDIDO" -> CrimsonDanger
                        else -> AmberTertiary
                    }
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (vendor.verifiedStatus != "VERIFICADO") {
                    Button(
                        onClick = { onChangeStatus("VERIFICADO") },
                        enabled = enabled,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Verificar")
                    }
                }
                if (vendor.verifiedStatus != "SUSPENDIDO") {
                    OutlinedButton(
                        onClick = { onChangeStatus("SUSPENDIDO") },
                        enabled = enabled,
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = kalpeColors.danger),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.Block, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Suspender")
                    }
                }
                OutlinedButton(
                    onClick = onChangePlan,
                    enabled = enabled
                ) {
                    Icon(Icons.Rounded.WorkspacePremium, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(vendor.planTier)
                }
            }
        }
    }
}

@Composable
private fun SuperAdminWorkspaceCard(
    workspace: PlatformWorkspaceSummary,
    enabled: Boolean,
    onChangePlan: () -> Unit
) {
    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = workspace.name,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Dueño: ${workspace.ownerName} • ${workspace.memberCount} miembro(s)",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            OutlinedButton(
                onClick = onChangePlan,
                enabled = enabled
            ) {
                Icon(Icons.Rounded.WorkspacePremium, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(workspace.planTier)
            }
        }
    }
}
