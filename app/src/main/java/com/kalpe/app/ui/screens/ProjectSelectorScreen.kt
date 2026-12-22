package com.kalpe.app.ui.screens

import com.kalpe.app.ui.theme.kalpeColors
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.AddBusiness
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.Apartment
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.HelpOutline
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PrivacyTip
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material.icons.rounded.TipsAndUpdates
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kalpe.app.R
import com.kalpe.app.data.model.AccessRequestStatus
import com.kalpe.app.data.model.ProjectSecurityHelper
import com.kalpe.app.data.model.SharedWorkspace
import com.kalpe.app.data.model.WorkspaceAccessRequest
import com.kalpe.app.ui.components.AsyncDrawableImage
import com.kalpe.app.ui.components.OnboardingHelpGuides
import com.kalpe.app.ui.components.QrScannerDialog
import com.kalpe.app.ui.components.StandaloneHelpTourOverlay
import com.kalpe.app.ui.components.StatusPill
import com.kalpe.app.ui.components.spotlightTarget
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
import com.kalpe.app.ui.theme.NavyPrimaryDark
import com.kalpe.app.data.market.MarketVendor
import com.kalpe.app.data.market.MarketVerifiedStatus
import com.kalpe.app.data.repository.TeamWorkspaceRepository
import com.kalpe.app.viewmodel.ProjectsLoadState

/**
 * Commercial white-label corporate workspace selector presented after Google Sign-In.
 * Replaces any exposed one-tap reset button with a PIN-protected (4-6 digits per project)
 * Admin modal supporting Edit Project, Restore Base Data, Change PIN, and Delete Project.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProjectSelectorScreen(
    userName: String,
    userEmail: String,
    currentUserId: String,
    projectsLoadState: ProjectsLoadState,
    syncStatusMessage: String?,
    snackbarMessage: String?,
    onClearSnackbar: () -> Unit,
    onRefreshProjects: () -> Unit,
    onOpenProject: (SharedWorkspace) -> Unit,
    onVerifyAndOpenMemberProject: (SharedWorkspace, username: String, password: String, onError: (String) -> Unit) -> Unit,
    myAccessRequests: List<WorkspaceAccessRequest> = emptyList(),
    onCreateBlankProject: (
        projectName: String,
        firstCompanyName: String?,
        firstCompanyShortName: String?,
        firstCompanyRif: String?,
        industryProfile: String?,
        enabledModules: List<String>?
    ) -> Unit,
    onCreateDemoProject: () -> Unit,
    onSetProjectPin: (workspace: SharedWorkspace, newPin: String, onResult: ((Boolean, String?) -> Unit)?) -> Unit,
    onVerifyProjectPin: (workspace: SharedWorkspace, rawPin: String, onResult: (TeamWorkspaceRepository.PinVerifyStatus, String?) -> Unit) -> Unit,
    onUpdateProjectMetadata: (workspace: SharedWorkspace, newName: String, newDescription: String) -> Unit,
    onDeleteProject: (workspace: SharedWorkspace) -> Unit,
    onJoinProjectByCode: (code: String) -> Unit,
    myMarketVendors: List<MarketVendor> = emptyList(),
    onOpenVendorPortal: () -> Unit = {},
    isSuperAdmin: Boolean = false,
    onOpenSuperAdmin: () -> Unit = {},
    onOpenLegalPrivacy: () -> Unit = {},
    onSignOut: () -> Unit
) {
    val projects = (projectsLoadState as? ProjectsLoadState.Success)?.projects.orEmpty()
    val verifiedFromServer = (projectsLoadState as? ProjectsLoadState.Success)?.verifiedFromServer == true
    val snackbarHostState = remember { SnackbarHostState() }
    var showCreateBlankDialog by remember { mutableStateOf(false) }
    var showJoinCodeDialog by remember { mutableStateOf(false) }
    var showQrScanner by remember { mutableStateOf(false) }
    var adminTargetProject by remember { mutableStateOf<SharedWorkspace?>(null) }
    var memberLoginTarget by remember { mutableStateOf<SharedWorkspace?>(null) }
    var showSelectorHelpTour by remember { mutableStateOf(false) }
    var openSelectorHelpInTips by remember { mutableStateOf(false) }

    LaunchedEffect(snackbarMessage) {
        val msg = snackbarMessage
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            onClearSnackbar()
        }
    }

    val isBusy = syncStatusMessage != null

    Box(modifier = Modifier.fillMaxSize()) {
    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 640.dp),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                brush = Brush.linearGradient(
                                    colors = listOf(
                                        Color(0xFF0E141D),
                                        NavyPrimaryDark,
                                        Color(0xFF1F344D)
                                    )
                                ),
                                shape = RoundedCornerShape(22.dp)
                            )
                            .padding(20.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color = Color.White.copy(alpha = 0.14f),
                                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.25f))
                                    ) {
                                        AsyncDrawableImage(
                                            resId = R.drawable.ic_kalpe_logo,
                                            contentDescription = "Logotipo de Kálpe",
                                            maxDimPx = 192,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .padding(4.dp)
                                                .size(40.dp)
                                                .clip(RoundedCornerShape(10.dp))
                                        )
                                    }
                                    Spacer(Modifier.width(12.dp))
                                    Column {
                                        Text(
                                            text = "Kálpe",
                                            style = MaterialTheme.typography.titleLarge,
                                            color = Color.White,
                                            fontWeight = FontWeight.ExtraBold
                                        )
                                        Text(
                                            text = "Suite Corporativa en la Nube",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color(0xFFB6C8DF),
                                            letterSpacing = 0.5.sp
                                        )
                                    }
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    IconButton(
                                        onClick = {
                                            openSelectorHelpInTips = false
                                            showSelectorHelpTour = true
                                        },
                                        modifier = Modifier.testTag("selector_help_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.HelpOutline,
                                            contentDescription = "Guía paso a paso para crear y administrar proyectos",
                                            tint = Color.White
                                        )
                                    }
                                    IconButton(
                                        onClick = onRefreshProjects,
                                        enabled = !isBusy,
                                        modifier = Modifier
                                            .spotlightTarget("selector_refresh_btn")
                                            .testTag("selector_refresh_projects_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Refresh,
                                            contentDescription = "Actualizar espacios desde la nube",
                                            tint = Color.White
                                        )
                                    }
                                    IconButton(
                                        onClick = onSignOut,
                                        modifier = Modifier.testTag("selector_sign_out_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Rounded.Logout,
                                            contentDescription = "Cerrar sesión",
                                            tint = Color.White
                                        )
                                    }
                                }
                            }

                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = "Bienvenido, $userName",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = Color.White,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "Selecciona tu espacio corporativo o crea una nueva organización completamente independiente.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color(0xFFCBD5E1)
                                )
                            }

                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = { showCreateBlankDialog = true },
                                    enabled = !isBusy,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = Color.White,
                                        contentColor = NavyPrimaryDark
                                    ),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .spotlightTarget("selector_create_project_btn")
                                        .testTag("create_blank_project_button")
                                ) {
                                    Icon(Icons.Rounded.AddBusiness, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Nuevo Espacio", fontWeight = FontWeight.Bold)
                                }
                                FilledTonalButton(
                                    onClick = { showJoinCodeDialog = true },
                                    enabled = !isBusy,
                                    colors = ButtonDefaults.filledTonalButtonColors(
                                        containerColor = Color.White.copy(alpha = 0.16f),
                                        contentColor = Color.White
                                    ),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .spotlightTarget("selector_join_code_btn")
                                        .testTag("join_project_code_button")
                                ) {
                                    Icon(Icons.Rounded.Key, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Código")
                                }
                                FilledTonalButton(
                                    onClick = { showQrScanner = true },
                                    enabled = !isBusy,
                                    colors = ButtonDefaults.filledTonalButtonColors(
                                        containerColor = CyanSecondary.copy(alpha = 0.35f),
                                        contentColor = Color.White
                                    ),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .spotlightTarget("selector_join_qr_btn")
                                        .testTag("join_project_qr_button")
                                ) {
                                    Icon(Icons.Rounded.QrCodeScanner, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Escanear QR")
                                }
                                FilledTonalButton(
                                    onClick = {
                                        openSelectorHelpInTips = true
                                        showSelectorHelpTour = true
                                    },
                                    enabled = !isBusy,
                                    colors = ButtonDefaults.filledTonalButtonColors(
                                        containerColor = Color.White.copy(alpha = 0.12f),
                                        contentColor = Color(0xFFE2E8F0)
                                    ),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("selector_hero_help_button")
                                ) {
                                    Icon(Icons.Rounded.TipsAndUpdates, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Cómo empezar")
                                }
                            }
                        }
                    }
                }

                if (syncStatusMessage != null) {
                    item {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = kalpeColors.slateContainer,
                            border = BorderStroke(1.dp, CyanSecondary.copy(alpha = 0.45f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(22.dp),
                                    strokeWidth = 2.5.dp,
                                    color = kalpeColors.slate
                                )
                                Text(
                                    text = syncStatusMessage,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = NavyPrimaryDark,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }
                }

                item(key = "kalpe_market_vendor_portal_card") {
                    val primaryVendor = myMarketVendors.firstOrNull()
                    ElevatedCard(
                        onClick = onOpenVendorPortal,
                        modifier = Modifier
                            .fillMaxWidth()
                            .spotlightTarget("selector_vendor_portal_card")
                            .testTag("selector_vendor_portal_card")
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color = kalpeColors.slateContainer
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Storefront,
                                            contentDescription = null,
                                            tint = kalpeColors.slate,
                                            modifier = Modifier
                                                .padding(11.dp)
                                                .size(24.dp)
                                        )
                                    }
                                    Spacer(Modifier.width(12.dp))
                                    Column {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                                        ) {
                                            Text(
                                                text = if (primaryVendor != null) {
                                                    primaryVendor.companyName
                                                } else {
                                                    "Kálpe Market — Proveedores"
                                                },
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            if (primaryVendor?.isVerified() == true) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Verified,
                                                    contentDescription = "Verificado",
                                                    tint = kalpeColors.success,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            }
                                        }
                                        Text(
                                            text = if (primaryVendor != null) {
                                                "${primaryVendor.rif} • Trust ${primaryVendor.trustScore}/1000" +
                                                    if (myMarketVendors.size > 1) " • ${myMarketVendors.size} perfiles" else ""
                                            } else {
                                                "Vende productos, servicios o maquinaria a empresas sin crear un ERP"
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                StatusPill(
                                    label = when (primaryVendor?.verifiedEnum()) {
                                        MarketVerifiedStatus.VERIFICADO -> "Verificado"
                                        MarketVerifiedStatus.PENDIENTE -> "Activo"
                                        MarketVerifiedStatus.SUSPENDIDO -> "Suspendido"
                                        null -> "Gratis B2B"
                                    },
                                    containerColor = when (primaryVendor?.verifiedEnum()) {
                                        MarketVerifiedStatus.VERIFICADO -> EmeraldContainer
                                        MarketVerifiedStatus.PENDIENTE -> CyanContainer
                                        MarketVerifiedStatus.SUSPENDIDO -> CrimsonContainer
                                        null -> EmeraldContainer
                                    },
                                    contentColor = when (primaryVendor?.verifiedEnum()) {
                                        MarketVerifiedStatus.VERIFICADO -> EmeraldSuccess
                                        MarketVerifiedStatus.PENDIENTE -> CyanSecondary
                                        MarketVerifiedStatus.SUSPENDIDO -> CrimsonDanger
                                        null -> EmeraldSuccess
                                    }
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End
                            ) {
                                FilledTonalButton(
                                    onClick = onOpenVendorPortal,
                                    enabled = !isBusy,
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.testTag("selector_open_vendor_portal_button")
                                ) {
                                    Text(
                                        if (primaryVendor != null) "Abrir Portal de Proveedor"
                                        else "Crear Perfil de Proveedor Gratuito"
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .spotlightTarget("selector_projects_header"),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Espacios Corporativos",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            when (projectsLoadState) {
                                is ProjectsLoadState.Success -> {
                                    StatusPill(
                                        label = if (verifiedFromServer) "Nube sincronizada" else "Actualizando...",
                                        containerColor = if (verifiedFromServer) kalpeColors.successContainer else kalpeColors.slateContainer,
                                        contentColor = if (verifiedFromServer) kalpeColors.success else kalpeColors.slate
                                    )
                                    StatusPill(
                                        label = "${projects.size} activo(s)",
                                        containerColor = kalpeColors.navyContainer,
                                        contentColor = kalpeColors.navy
                                    )
                                }
                                is ProjectsLoadState.Loading -> {
                                    StatusPill(
                                        label = "Sincronizando...",
                                        containerColor = kalpeColors.slateContainer,
                                        contentColor = kalpeColors.slate
                                    )
                                }
                                is ProjectsLoadState.Error -> {
                                    StatusPill(
                                        label = "Sin conexión",
                                        containerColor = kalpeColors.dangerContainer,
                                        contentColor = kalpeColors.danger
                                    )
                                }
                            }
                        }
                    }
                }

                when (projectsLoadState) {
                    is ProjectsLoadState.Loading -> {
                        item {
                            ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 32.dp, horizontal = 20.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    CircularProgressIndicator(color = kalpeColors.slate)
                                    Text(
                                        text = projectsLoadState.message,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "Confirmando tus organizaciones guardadas con Firebase antes de mostrar la lista.",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }

                    is ProjectsLoadState.Error -> {
                        item {
                            ElevatedCard(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("projects_error_card")
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(24.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Surface(shape = CircleShape, color = kalpeColors.dangerContainer) {
                                        Icon(
                                            imageVector = Icons.Rounded.CloudOff,
                                            contentDescription = "Error de conexión",
                                            tint = kalpeColors.danger,
                                            modifier = Modifier
                                                .padding(14.dp)
                                                .size(28.dp)
                                        )
                                    }
                                    Text(
                                        text = "No se pudieron cargar tus espacios",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = projectsLoadState.message,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = "Tus proyectos guardados están seguros en la nube. Pulsa Reintentar para sincronizar.",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Button(
                                        onClick = onRefreshProjects,
                                        enabled = !isBusy,
                                        modifier = Modifier.testTag("retry_load_projects_button")
                                    ) {
                                        Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(8.dp))
                                        Text("Reintentar conexión")
                                    }
                                }
                            }
                        }
                    }

                    is ProjectsLoadState.Success -> if (projects.isEmpty()) {
                        item {
                            ElevatedCard(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .spotlightTarget("selector_empty_state_card")
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(24.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Surface(shape = CircleShape, color = kalpeColors.navyContainer) {
                                        Icon(
                                            imageVector = Icons.Rounded.FolderOpen,
                                            contentDescription = null,
                                            tint = kalpeColors.navy,
                                            modifier = Modifier
                                                .padding(14.dp)
                                                .size(28.dp)
                                        )
                                    }
                                    Text(
                                        text = "Inicia tu primer espacio empresarial",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "Crea un entorno desde cero para tu empresa (con empresa inicial lista para guardar datos) o únete con un código o QR.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Spacer(Modifier.height(4.dp))
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                            Button(
                                                onClick = { showCreateBlankDialog = true },
                                                enabled = !isBusy
                                            ) {
                                                Icon(Icons.Rounded.AddBusiness, contentDescription = null, modifier = Modifier.size(18.dp))
                                                Spacer(Modifier.width(6.dp))
                                                Text("Crear Nuevo Espacio")
                                            }
                                            OutlinedButton(
                                                onClick = onRefreshProjects,
                                                enabled = !isBusy
                                            ) {
                                                Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text("Actualizar")
                                            }
                                        }
                                        FilledTonalButton(
                                            onClick = onCreateDemoProject,
                                            enabled = !isBusy,
                                            modifier = Modifier.testTag("explore_demo_sample_button")
                                        ) {
                                            Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text("Explorar con Datos de Ejemplo")
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                    itemsIndexed(projects, key = { _, it -> it.id }) { idx, project ->
                        val isOwner = project.isOwner(currentUserId)
                        val role = project.roleForUser(currentUserId)
                        val handleOpenClick = {
                            if (!isBusy) {
                                if (isOwner) onOpenProject(project) else memberLoginTarget = project
                            }
                        }

                        ElevatedCard(
                            onClick = handleOpenClick,
                            modifier = Modifier
                                .fillMaxWidth()
                                .then(if (idx == 0) Modifier.spotlightTarget("selector_first_project_card") else Modifier)
                                .testTag("project_card_${project.id}")
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Surface(
                                            shape = RoundedCornerShape(14.dp),
                                            color = kalpeColors.navyContainer
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Apartment,
                                                contentDescription = null,
                                                tint = kalpeColors.navy,
                                                modifier = Modifier
                                                    .padding(11.dp)
                                                    .size(24.dp)
                                            )
                                        }
                                        Spacer(Modifier.width(12.dp))
                                        Column {
                                            Text(
                                                text = project.name,
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            if (project.description.isNotBlank()) {
                                                Text(
                                                    text = project.description,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Groups,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    modifier = Modifier.size(14.dp)
                                                )
                                                Text(
                                                    text = "${project.memberUids.size} miembro(s) • " +
                                                        if (project.hasConfiguredPin()) "Protegido con PIN" else "Sin PIN asignado",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                    }
                                    Spacer(Modifier.width(8.dp))
                                    StatusPill(
                                        label = if (isOwner) "Admin" else role.shortLabel,
                                        containerColor = if (isOwner) kalpeColors.successContainer else kalpeColors.slateContainer,
                                        contentColor = if (isOwner) kalpeColors.success else kalpeColors.slate
                                    )
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    if (isOwner) {
                                        OutlinedButton(
                                            onClick = { adminTargetProject = project },
                                            enabled = !isBusy,
                                            shape = RoundedCornerShape(10.dp),
                                            modifier = Modifier.testTag("manage_project_pin_button_${project.id}")
                                        ) {
                                            Icon(
                                                imageVector = if (project.hasConfiguredPin()) Icons.Rounded.Lock else Icons.Rounded.AdminPanelSettings,
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Spacer(Modifier.width(6.dp))
                                            Text("Administrar")
                                        }
                                    } else {
                                        Text(
                                            text = "Datos aislados y sincronizados",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Button(
                                        onClick = {
                                            if (isOwner) onOpenProject(project) else memberLoginTarget = project
                                        },
                                        enabled = !isBusy,
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.testTag("open_project_button_${project.id}")
                                    ) {
                                        Text(if (isOwner) "Ingresar" else "Ingresar c/ Clave")
                                        Spacer(Modifier.width(6.dp))
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                    }
                                }
                            }
                        }
                    }
                }

                if (myAccessRequests.isNotEmpty()) {
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = "Solicitudes de Acceso (${myAccessRequests.size})",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            myAccessRequests.forEach { req ->
                                val reqStatus = req.statusEnum()
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = when (reqStatus) {
                                        AccessRequestStatus.PENDIENTE -> AmberContainer.copy(alpha = 0.55f)
                                        AccessRequestStatus.APROBADA -> EmeraldContainer.copy(alpha = 0.55f)
                                        AccessRequestStatus.RECHAZADA -> CrimsonContainer.copy(alpha = 0.55f)
                                    },
                                    border = BorderStroke(
                                        1.dp,
                                        when (reqStatus) {
                                            AccessRequestStatus.PENDIENTE -> AmberTertiary.copy(alpha = 0.5f)
                                            AccessRequestStatus.APROBADA -> EmeraldSuccess.copy(alpha = 0.5f)
                                            AccessRequestStatus.RECHAZADA -> CrimsonDanger.copy(alpha = 0.5f)
                                        }
                                    ),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = req.workspaceName,
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier.weight(1f)
                                            )
                                            StatusPill(
                                                label = reqStatus.label,
                                                containerColor = when (reqStatus) {
                                                    AccessRequestStatus.PENDIENTE -> AmberContainer
                                                    AccessRequestStatus.APROBADA -> EmeraldContainer
                                                    AccessRequestStatus.RECHAZADA -> CrimsonContainer
                                                },
                                                contentColor = when (reqStatus) {
                                                    AccessRequestStatus.PENDIENTE -> AmberTertiary
                                                    AccessRequestStatus.APROBADA -> EmeraldSuccess
                                                    AccessRequestStatus.RECHAZADA -> CrimsonDanger
                                                }
                                            )
                                        }
                                        Text(
                                            text = "Código: ${req.inviteCode} • Rol: ${req.roleEnum().label}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        when (reqStatus) {
                                            AccessRequestStatus.PENDIENTE -> {
                                                Text(
                                                    text = "Esperando que Gerencia apruebe tu correo ($userEmail) y te asigne usuario y clave.",
                                                    style = MaterialTheme.typography.bodySmall
                                                )
                                            }
                                            AccessRequestStatus.APROBADA -> {
                                                Text(
                                                    text = "Aprobada • Usuario asignado: @${req.assignedUsername.ifBlank { "por confirmar" }}. Toca 'Ingresar c/ Clave' arriba.",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = kalpeColors.success
                                                )
                                            }
                                            AccessRequestStatus.RECHAZADA -> {
                                                Text(
                                                    text = req.rejectionReason.ifBlank { "Solicitud rechazada por Gerencia." },
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = kalpeColors.danger
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                item {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (isSuperAdmin) {
                            FilledTonalButton(
                                onClick = onOpenSuperAdmin,
                                enabled = !isBusy,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("selector_open_super_admin_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.AdminPanelSettings,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text("Consola Super-Admin Kálpe")
                            }
                        }
                        OutlinedButton(
                            onClick = onOpenLegalPrivacy,
                            enabled = !isBusy,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .spotlightTarget("selector_legal_privacy_btn")
                                .testTag("selector_open_legal_privacy_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PrivacyTip,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text("Privacidad, Legal y Eliminación de Cuenta")
                        }
                    }
                }

                if (userEmail.isNotBlank()) {
                    item {
                        Text(
                            text = "Sesión activa: $userEmail",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 4.dp)
                        )
                    }
                }
            }
        }
    }

    if (showSelectorHelpTour) {
        StandaloneHelpTourOverlay(
            guideTitle = "Guía de Espacios • Kálpe",
            guideSubtitle = "Aprende a crear proyectos, invitar equipo, usar Kálpe Market y proteger con PIN.",
            steps = OnboardingHelpGuides.projectSelectorSteps,
            tips = OnboardingHelpGuides.projectSelectorTips,
            startInTipsMode = openSelectorHelpInTips,
            onDismiss = { showSelectorHelpTour = false },
            onActionTriggered = { actionId ->
                when (actionId) {
                    OnboardingHelpGuides.ACTION_CREATE_PROJECT -> showCreateBlankDialog = true
                    OnboardingHelpGuides.ACTION_JOIN_CODE -> showJoinCodeDialog = true
                    OnboardingHelpGuides.ACTION_SCAN_QR -> showQrScanner = true
                    OnboardingHelpGuides.ACTION_OPEN_VENDOR_PORTAL -> onOpenVendorPortal()
                    OnboardingHelpGuides.ACTION_CREATE_DEMO -> onCreateDemoProject()
                }
            }
        )
    }
    }

    if (showCreateBlankDialog) {
        CreateBlankProjectDialog(
            onDismiss = { showCreateBlankDialog = false },
            onConfirm = { projName, compName, compShort, compRif, profile, modules ->
                showCreateBlankDialog = false
                onCreateBlankProject(projName, compName, compShort, compRif, profile, modules)
            }
        )
    }

    if (showJoinCodeDialog) {
        var codeInput by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showJoinCodeDialog = false },
            title = { Text("Solicitar Acceso a un Espacio") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Ingresa el código de invitación compartido por Gerencia. Tu correo Google ($userEmail) se enviará para aprobación y asignación de usuario y clave.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedTextField(
                        value = codeInput,
                        onValueChange = { codeInput = it.uppercase() },
                        label = { Text("Código de Invitación") },
                        placeholder = { Text("Ej. EMP-2026-01") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("selector_join_code_input")
                    )
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Lightbulb,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "Consejo: El administrador genera este código dentro de Equipo y Roles → pestaña Equipo de tu empresa.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val cleaned = codeInput.trim()
                        showJoinCodeDialog = false
                        if (cleaned.length >= 4) onJoinProjectByCode(cleaned)
                    },
                    enabled = codeInput.trim().length >= 4,
                    modifier = Modifier.testTag("selector_confirm_join_button")
                ) {
                    Text("Enviar Solicitud")
                }
            },
            dismissButton = {
                TextButton(onClick = { showJoinCodeDialog = false }) { Text("Cancelar") }
            }
        )
    }

    if (showQrScanner) {
        QrScannerDialog(
            onDismiss = { showQrScanner = false },
            onCodeScanned = { scanned ->
                showQrScanner = false
                val cleaned = scanned.trim()
                val code = when {
                    cleaned.startsWith("KALPE:JOIN:", ignoreCase = true) ->
                        cleaned.substringAfter("KALPE:JOIN:").trim()
                    cleaned.startsWith("NEXUSERP:JOIN:", ignoreCase = true) ->
                        cleaned.substringAfter("NEXUSERP:JOIN:").trim()
                    cleaned.startsWith("NEXUS_INVITE:", ignoreCase = true) ->
                        cleaned.substringAfter(":").trim()
                    else -> cleaned
                }
                if (code.length >= 4) onJoinProjectByCode(code)
            }
        )
    }

    memberLoginTarget?.let { targetWs ->
        var usernameInput by remember(targetWs.id) { mutableStateOf("") }
        var passwordInput by remember(targetWs.id) { mutableStateOf("") }
        var authError by remember(targetWs.id) { mutableStateOf<String?>(null) }
        AlertDialog(
            onDismissRequest = { memberLoginTarget = null },
            icon = { Icon(Icons.Rounded.Lock, contentDescription = null, tint = kalpeColors.navy) },
            title = { Text("Ingresar a ${targetWs.name}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Este espacio pertenece a ${targetWs.ownerName}. Ingresa el usuario y clave asignados por Gerencia en Equipo y Roles.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = usernameInput,
                        onValueChange = {
                            usernameInput = it.lowercase()
                            authError = null
                        },
                        label = { Text("Usuario asignado *") },
                        placeholder = { Text("ej. juan.almacen") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("member_project_username_input")
                    )
                    OutlinedTextField(
                        value = passwordInput,
                        onValueChange = {
                            passwordInput = it
                            authError = null
                        },
                        label = { Text("Clave asignada *") },
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("member_project_password_input")
                    )
                    authError?.let { err ->
                        Text(
                            text = err,
                            color = kalpeColors.danger,
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onVerifyAndOpenMemberProject(
                            targetWs,
                            usernameInput,
                            passwordInput
                        ) { err -> authError = err }
                    },
                    enabled = !isBusy && usernameInput.trim().length >= 3 && passwordInput.trim().length >= 4,
                    modifier = Modifier.testTag("member_project_login_button")
                ) {
                    Text("Validar e Ingresar")
                }
            },
            dismissButton = {
                TextButton(onClick = { memberLoginTarget = null }) { Text("Cancelar") }
            }
        )
    }

    val target = adminTargetProject
    if (target != null) {
        val latestTarget = projects.firstOrNull { it.id == target.id } ?: target
        ProjectPinAdminDialog(
            workspace = latestTarget,
            isOwnerAccount = latestTarget.ownerUid == currentUserId,
            onDismiss = { adminTargetProject = null },
            onSaveNewPin = { newPin, cb -> onSetProjectPin(latestTarget, newPin, cb) },
            onVerifyPin = { rawPin, cb -> onVerifyProjectPin(latestTarget, rawPin, cb) },
            onEditProject = { newName, newDesc ->
                onUpdateProjectMetadata(latestTarget, newName, newDesc)
                adminTargetProject = null
            },
            onDeleteProject = {
                adminTargetProject = null
                onDeleteProject(latestTarget)
            }
        )
    }
}

private enum class PinAdminStage { SETUP_PIN, VERIFY_PIN, RESET_PIN, UNLOCKED_MENU, EDIT_FORM, CHANGE_PIN, CONFIRM_DELETE }

@Composable
private fun ProjectPinAdminDialog(
    workspace: SharedWorkspace,
    isOwnerAccount: Boolean,
    onDismiss: () -> Unit,
    onSaveNewPin: (newPin: String, onResult: (Boolean, String?) -> Unit) -> Unit,
    onVerifyPin: (rawPin: String, onResult: (TeamWorkspaceRepository.PinVerifyStatus, String?) -> Unit) -> Unit,
    onEditProject: (newName: String, newDescription: String) -> Unit,
    onDeleteProject: () -> Unit
) {
    var stage by remember(workspace.id, workspace.hasConfiguredPin()) {
        mutableStateOf(if (workspace.hasConfiguredPin()) PinAdminStage.VERIFY_PIN else PinAdminStage.SETUP_PIN)
    }
    var pinInput by remember { mutableStateOf("") }
    var pinConfirm by remember { mutableStateOf("") }
    var pinError by remember { mutableStateOf<String?>(null) }
    var infoBanner by remember { mutableStateOf<String?>(null) }
    var verifyingPin by remember { mutableStateOf(false) }
    var savingPin by remember { mutableStateOf(false) }
    var nameInput by remember(workspace.id) { mutableStateOf(workspace.name) }
    var descInput by remember(workspace.id) { mutableStateOf(workspace.description) }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Rounded.Lock,
                contentDescription = null,
                tint = kalpeColors.navy
            )
        },
        title = {
            Text(
                when (stage) {
                    PinAdminStage.SETUP_PIN -> "Crear PIN de Seguridad"
                    PinAdminStage.VERIFY_PIN -> "Verificar PIN — ${workspace.name}"
                    PinAdminStage.RESET_PIN -> "Restablecer PIN (Propietario)"
                    PinAdminStage.UNLOCKED_MENU -> "Administrar ${workspace.name}"
                    PinAdminStage.EDIT_FORM -> "Editar Proyecto"
                    PinAdminStage.CHANGE_PIN -> "Cambiar PIN de Seguridad"
                    PinAdminStage.CONFIRM_DELETE -> "Eliminar Proyecto"
                }
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                infoBanner?.let { banner ->
                    Surface(color = kalpeColors.navyContainer, shape = RoundedCornerShape(10.dp)) {
                        Text(
                            text = banner,
                            style = MaterialTheme.typography.labelSmall,
                            color = kalpeColors.onNavyContainer,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }
                when (stage) {
                    PinAdminStage.SETUP_PIN, PinAdminStage.CHANGE_PIN, PinAdminStage.RESET_PIN -> {
                        Text(
                            text = when (stage) {
                                PinAdminStage.SETUP_PIN ->
                                    "Antes de editar, restaurar o borrar '${workspace.name}', crea una clave de seguridad (PIN de 4 a 6 dígitos)."
                                PinAdminStage.RESET_PIN ->
                                    "Tu sesión de Google confirma que eres el propietario de '${workspace.name}'. Define un nuevo PIN numérico de 4 a 6 dígitos para reemplazar el anterior."
                                else ->
                                    "Ingresa tu nuevo PIN numérico de 4 a 6 dígitos para proteger este proyecto."
                            },
                            style = MaterialTheme.typography.bodySmall
                        )
                        OutlinedTextField(
                            value = pinInput,
                            onValueChange = {
                                val digits = it.filter(Char::isDigit).take(6)
                                pinInput = digits
                                pinError = null
                            },
                            label = { Text("Nuevo PIN (4 a 6 dígitos)") },
                            visualTransformation = PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                            singleLine = true,
                            enabled = !savingPin,
                            modifier = Modifier.fillMaxWidth().testTag("project_pin_setup_input")
                        )
                        OutlinedTextField(
                            value = pinConfirm,
                            onValueChange = {
                                val digits = it.filter(Char::isDigit).take(6)
                                pinConfirm = digits
                                pinError = null
                            },
                            label = { Text("Confirmar PIN") },
                            visualTransformation = PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                            singleLine = true,
                            enabled = !savingPin,
                            modifier = Modifier.fillMaxWidth().testTag("project_pin_confirm_input")
                        )
                        pinError?.let { Text(it, color = kalpeColors.danger, style = MaterialTheme.typography.labelSmall) }
                    }

                    PinAdminStage.VERIFY_PIN -> {
                        Text(
                            text = "Ingresa el PIN de seguridad (4 a 6 dígitos) para desbloquear la edición o eliminación de este proyecto.",
                            style = MaterialTheme.typography.bodySmall
                        )
                        OutlinedTextField(
                            value = pinInput,
                            onValueChange = {
                                val digits = it.filter(Char::isDigit).take(6)
                                pinInput = digits
                                pinError = null
                            },
                            label = { Text("PIN de Seguridad") },
                            visualTransformation = PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                            singleLine = true,
                            enabled = !verifyingPin,
                            modifier = Modifier.fillMaxWidth().testTag("project_pin_verify_input")
                        )
                        pinError?.let { Text(it, color = kalpeColors.danger, style = MaterialTheme.typography.labelSmall) }
                        if (isOwnerAccount) {
                            TextButton(
                                onClick = {
                                    pinInput = ""
                                    pinConfirm = ""
                                    pinError = null
                                    infoBanner = null
                                    stage = PinAdminStage.RESET_PIN
                                },
                                modifier = Modifier.testTag("project_pin_owner_reset_button")
                            ) {
                                Text("¿Olvidaste tu PIN? Restablecer como Propietario")
                            }
                        }
                    }

                    PinAdminStage.UNLOCKED_MENU -> {
                        StatusPill(
                            label = "PIN Verificado • Control de Propietario",
                            containerColor = kalpeColors.successContainer,
                            contentColor = kalpeColors.success
                        )
                        FilledTonalButton(
                            onClick = { stage = PinAdminStage.EDIT_FORM },
                            modifier = Modifier.fillMaxWidth().testTag("pin_action_edit_project")
                        ) {
                            Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Editar Nombre y Descripción")
                        }
                        FilledTonalButton(
                            onClick = {
                                pinInput = ""
                                pinConfirm = ""
                                pinError = null
                                infoBanner = null
                                stage = PinAdminStage.CHANGE_PIN
                            },
                            modifier = Modifier.fillMaxWidth().testTag("pin_action_change_pin")
                        ) {
                            Icon(Icons.Rounded.Key, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Cambiar PIN de Seguridad")
                        }
                        HorizontalDivider()
                        OutlinedButton(
                            onClick = { stage = PinAdminStage.CONFIRM_DELETE },
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = kalpeColors.danger),
                            border = BorderStroke(1.dp, kalpeColors.danger.copy(alpha = 0.5f)),
                            modifier = Modifier.fillMaxWidth().testTag("pin_action_delete_project")
                        ) {
                            Icon(Icons.Rounded.DeleteForever, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Borrar Proyecto")
                        }
                    }

                    PinAdminStage.EDIT_FORM -> {
                        OutlinedTextField(
                            value = nameInput,
                            onValueChange = { nameInput = it },
                            label = { Text("Nombre del Proyecto *") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = descInput,
                            onValueChange = { descInput = it },
                            label = { Text("Descripción / Notas") },
                            minLines = 2,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    PinAdminStage.CONFIRM_DELETE -> {
                        Surface(color = kalpeColors.dangerContainer, shape = RoundedCornerShape(10.dp)) {
                            Text(
                                text = "PELIGRO: Estás a punto de eliminar definitivamente el espacio '${workspace.name}' y sus códigos de invitación. Esta acción no se puede deshacer.",
                                style = MaterialTheme.typography.bodySmall,
                                color = kalpeColors.danger,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            when (stage) {
                PinAdminStage.SETUP_PIN, PinAdminStage.CHANGE_PIN, PinAdminStage.RESET_PIN -> {
                    Button(
                        enabled = !savingPin,
                        onClick = {
                            when {
                                !ProjectSecurityHelper.isValidPinFormat(pinInput) ->
                                    pinError = "El PIN debe tener entre 4 y 6 dígitos."
                                pinInput != pinConfirm ->
                                    pinError = "Los PIN ingresados no coinciden."
                                else -> {
                                    savingPin = true
                                    pinError = null
                                    onSaveNewPin(pinInput) { ok, errMsg ->
                                        savingPin = false
                                        if (ok) {
                                            pinInput = ""
                                            pinConfirm = ""
                                            infoBanner = "Nuevo PIN guardado y confirmado en el servidor."
                                            stage = PinAdminStage.UNLOCKED_MENU
                                        } else {
                                            pinError = errMsg ?: "No se pudo guardar el PIN en el servidor."
                                        }
                                    }
                                }
                            }
                        },
                        modifier = Modifier.testTag("confirm_save_project_pin_button")
                    ) {
                        Text(if (savingPin) "Guardando..." else "Guardar PIN")
                    }
                }

                PinAdminStage.VERIFY_PIN -> {
                    Button(
                        enabled = !verifyingPin && pinInput.length >= 4,
                        onClick = {
                            verifyingPin = true
                            pinError = null
                            onVerifyPin(pinInput) { status, msg ->
                                verifyingPin = false
                                when (status) {
                                    TeamWorkspaceRepository.PinVerifyStatus.MATCH -> {
                                        pinInput = ""
                                        pinError = null
                                        infoBanner = null
                                        stage = PinAdminStage.UNLOCKED_MENU
                                    }
                                    TeamWorkspaceRepository.PinVerifyStatus.NOT_CONFIGURED -> {
                                        pinInput = ""
                                        pinConfirm = ""
                                        pinError = null
                                        infoBanner = msg ?: "No se encontró un PIN guardado en el servidor. Configura uno ahora."
                                        stage = PinAdminStage.SETUP_PIN
                                    }
                                    TeamWorkspaceRepository.PinVerifyStatus.MISMATCH -> {
                                        pinError = msg ?: "El PIN ingresado no coincide. Intenta nuevamente."
                                    }
                                }
                            }
                        },
                        modifier = Modifier.testTag("confirm_verify_project_pin_button")
                    ) {
                        Text(if (verifyingPin) "Verificando..." else "Desbloquear")
                    }
                }

                PinAdminStage.EDIT_FORM -> {
                    Button(
                        onClick = { onEditProject(nameInput.trim(), descInput.trim()) },
                        enabled = nameInput.trim().length >= 2
                    ) {
                        Text("Guardar Cambios")
                    }
                }

                PinAdminStage.CONFIRM_DELETE -> {
                    Button(
                        onClick = onDeleteProject,
                        colors = ButtonDefaults.buttonColors(containerColor = kalpeColors.danger)
                    ) {
                        Text("Sí, Borrar")
                    }
                }

                PinAdminStage.UNLOCKED_MENU -> {
                    TextButton(onClick = onDismiss) { Text("Cerrar") }
                }
            }
        },
        dismissButton = {
            if (stage != PinAdminStage.UNLOCKED_MENU) {
                TextButton(
                    enabled = !savingPin && !verifyingPin,
                    onClick = {
                        when (stage) {
                            PinAdminStage.EDIT_FORM,
                            PinAdminStage.CHANGE_PIN,
                            PinAdminStage.CONFIRM_DELETE -> {
                                infoBanner = null
                                stage = PinAdminStage.UNLOCKED_MENU
                            }
                            PinAdminStage.RESET_PIN -> {
                                infoBanner = null
                                pinError = null
                                stage = PinAdminStage.VERIFY_PIN
                            }
                            else -> onDismiss()
                        }
                    }
                ) {
                    Text(if (stage in listOf(PinAdminStage.SETUP_PIN, PinAdminStage.VERIFY_PIN)) "Cancelar" else "Volver")
                }
            }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CreateBlankProjectDialog(
    onDismiss: () -> Unit,
    onConfirm: (
        projectName: String,
        firstCompanyName: String?,
        firstCompanyShortName: String?,
        firstCompanyRif: String?,
        industryProfile: String,
        enabledModules: List<String>
    ) -> Unit
) {
    var projectName by remember { mutableStateOf("") }
    var companyName by remember { mutableStateOf("") }
    var companyShort by remember { mutableStateOf("") }
    var companyRif by remember { mutableStateOf("") }
    var showCreationTips by remember { mutableStateOf(false) }
    var selectedProfile by remember { mutableStateOf(com.kalpe.app.data.industrial.IndustryProfile.SERVICIOS_MANTENIMIENTO) }
    var selectedModules by remember(selectedProfile) {
        mutableStateOf(selectedProfile.defaultModules.toSet())
    }
    var showCustomModules by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Nuevo Espacio Corporativo",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                IconButton(
                    onClick = { showCreationTips = !showCreationTips },
                    modifier = Modifier.testTag("create_project_help_toggle")
                ) {
                    Icon(
                        imageVector = if (showCreationTips) Icons.Rounded.TipsAndUpdates else Icons.Rounded.HelpOutline,
                        contentDescription = "Ver consejos para crear tu proyecto",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Configura una organización independiente en la nube. Si dejas los datos fiscales en blanco, crearemos automáticamente tu empresa inicial editable.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (showCreationTips) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.45f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("create_project_tips_card")
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Lightbulb,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.secondary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "Consejos para crear tu proyecto",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                            }
                            OnboardingHelpGuides.createProjectInlineTips.forEach { tip ->
                                Text(
                                    text = "• $tip",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                            }
                        }
                    }
                } else {
                    Surface(
                        onClick = { showCreationTips = true },
                        shape = RoundedCornerShape(10.dp),
                        color = kalpeColors.navyContainer.copy(alpha = 0.5f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Lightbulb,
                                contentDescription = null,
                                tint = kalpeColors.navy,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "¿Dudas sobre Proyecto vs Empresa, Alias o RIF? Toca aquí para ver consejos.",
                                style = MaterialTheme.typography.labelSmall,
                                color = kalpeColors.onNavyContainer
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = projectName,
                    onValueChange = { projectName = it },
                    label = { Text("Nombre de la Organización / Proyecto *") },
                    placeholder = { Text("Ej. Corporación Horizonte") },
                    supportingText = { Text("Nombre general de tu grupo o negocio en Kálpe.") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("new_project_name_input")
                )
                OutlinedTextField(
                    value = companyName,
                    onValueChange = { companyName = it },
                    label = { Text("Primera Razón Social (opcional)") },
                    placeholder = { Text("Ej. Inversiones Horizonte, C.A.") },
                    supportingText = { Text("Aparecerá como membrete en PDFs y facturas.") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = companyShort,
                        onValueChange = { companyShort = it },
                        label = { Text("Alias") },
                        placeholder = { Text("HRZ") },
                        supportingText = { Text("En códigos NE") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = companyRif,
                        onValueChange = { companyRif = it.uppercase() },
                        label = { Text("RIF") },
                        placeholder = { Text("J-12345678-9") },
                        supportingText = { Text("Fiscal SENIAT") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                HorizontalDivider()
                Text(
                    text = "Perfil de Industria (Módulos Activos)",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    com.kalpe.app.data.industrial.IndustryProfile.entries.forEach { prof ->
                        androidx.compose.material3.FilterChip(
                            selected = selectedProfile == prof,
                            onClick = { selectedProfile = prof },
                            label = { Text(prof.label, style = MaterialTheme.typography.labelSmall) },
                            modifier = Modifier.testTag("project_profile_${prof.code.lowercase()}")
                        )
                    }
                }
                Text(
                    text = selectedProfile.summary,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                TextButton(
                    onClick = { showCustomModules = !showCustomModules },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(if (showCustomModules) "Ocultar módulos avanzados" else "Personalizar módulos (${selectedModules.size})")
                }
                if (showCustomModules) {
                    com.kalpe.app.data.industrial.KalpeSystemModule.entries.forEach { mod ->
                        val checked = mod.code in selectedModules
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            androidx.compose.material3.Checkbox(
                                checked = checked,
                                onCheckedChange = { isChecked ->
                                    selectedModules = if (isChecked) selectedModules + mod.code else selectedModules - mod.code
                                }
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(mod.label, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                                Text(mod.description, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onConfirm(
                        projectName.trim(),
                        companyName.trim().ifBlank { null },
                        companyShort.trim().ifBlank { null },
                        companyRif.trim().ifBlank { null },
                        selectedProfile.code,
                        selectedModules.toList()
                    )
                },
                enabled = projectName.trim().length >= 2,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("confirm_create_blank_project_button")
            ) {
                Text("Crear Espacio")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("Cancelar")
            }
        }
    )
}
