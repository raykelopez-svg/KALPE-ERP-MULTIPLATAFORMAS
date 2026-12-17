package com.example.ui.screens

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.AddBusiness
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.Apartment
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Restore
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
import com.example.R
import com.example.data.model.ProjectSecurityHelper
import com.example.data.model.SharedWorkspace
import com.example.ui.components.AsyncDrawableImage
import com.example.ui.components.QrScannerDialog
import com.example.ui.components.StatusPill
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
import com.example.ui.theme.NavyPrimaryDark
import com.example.viewmodel.ProjectsLoadState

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
    onCreateBlankProject: (
        projectName: String,
        firstCompanyName: String?,
        firstCompanyShortName: String?,
        firstCompanyRif: String?
    ) -> Unit,
    onCreateOrReloadMansercaProject: (existing: SharedWorkspace?) -> Unit,
    onSetProjectPin: (workspace: SharedWorkspace, newPin: String) -> Unit,
    onUpdateProjectMetadata: (workspace: SharedWorkspace, newName: String, newDescription: String) -> Unit,
    onDeleteProject: (workspace: SharedWorkspace) -> Unit,
    onJoinProjectByCode: (code: String) -> Unit,
    onSignOut: () -> Unit
) {
    val projects = (projectsLoadState as? ProjectsLoadState.Success)?.projects.orEmpty()
    val verifiedFromServer = (projectsLoadState as? ProjectsLoadState.Success)?.verifiedFromServer == true
    val snackbarHostState = remember { SnackbarHostState() }
    var showCreateBlankDialog by remember { mutableStateOf(false) }
    var showJoinCodeDialog by remember { mutableStateOf(false) }
    var showQrScanner by remember { mutableStateOf(false) }
    var adminTargetProject by remember { mutableStateOf<SharedWorkspace?>(null) }

    LaunchedEffect(snackbarMessage) {
        val msg = snackbarMessage
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            onClearSnackbar()
        }
    }

    val isBusy = syncStatusMessage != null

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
                                        Color(0xFF071527),
                                        NavyPrimaryDark,
                                        Color(0xFF0D4F7A)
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
                                            resId = R.drawable.ic_nexuserp_logo_1797336877690,
                                            contentDescription = "Logotipo de NexusERP",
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
                                            text = "NexusERP",
                                            style = MaterialTheme.typography.titleLarge,
                                            color = Color.White,
                                            fontWeight = FontWeight.ExtraBold
                                        )
                                        Text(
                                            text = "Suite Corporativa en la Nube",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color(0xFF7DD3FC),
                                            letterSpacing = 0.5.sp
                                        )
                                    }
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    IconButton(
                                        onClick = onRefreshProjects,
                                        enabled = !isBusy,
                                        modifier = Modifier.testTag("selector_refresh_projects_button")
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
                                    modifier = Modifier.testTag("create_blank_project_button")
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
                                    modifier = Modifier.testTag("join_project_code_button")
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
                                    modifier = Modifier.testTag("join_project_qr_button")
                                ) {
                                    Icon(Icons.Rounded.QrCodeScanner, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Escanear QR")
                                }
                            }
                        }
                    }
                }

                if (syncStatusMessage != null) {
                    item {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = CyanContainer,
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
                                    color = CyanSecondary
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

                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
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
                                        containerColor = if (verifiedFromServer) EmeraldContainer else CyanContainer,
                                        contentColor = if (verifiedFromServer) EmeraldSuccess else CyanSecondary
                                    )
                                    StatusPill(
                                        label = "${projects.size} activo(s)",
                                        containerColor = NavyContainer,
                                        contentColor = NavyPrimary
                                    )
                                }
                                is ProjectsLoadState.Loading -> {
                                    StatusPill(
                                        label = "Sincronizando...",
                                        containerColor = CyanContainer,
                                        contentColor = CyanSecondary
                                    )
                                }
                                is ProjectsLoadState.Error -> {
                                    StatusPill(
                                        label = "Sin conexión",
                                        containerColor = CrimsonContainer,
                                        contentColor = CrimsonDanger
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
                                    CircularProgressIndicator(color = CyanSecondary)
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
                                    Surface(shape = CircleShape, color = CrimsonContainer) {
                                        Icon(
                                            imageVector = Icons.Rounded.CloudOff,
                                            contentDescription = "Error de conexión",
                                            tint = CrimsonDanger,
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
                            ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(24.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Surface(shape = CircleShape, color = NavyContainer) {
                                        Icon(
                                            imageVector = Icons.Rounded.FolderOpen,
                                            contentDescription = null,
                                            tint = NavyPrimary,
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
                                }
                            }
                        }
                    } else {
                    items(projects, key = { it.id }) { project ->
                        val isOwner = project.isOwner(currentUserId)
                        val role = project.roleForUser(currentUserId)

                        ElevatedCard(
                            onClick = { if (!isBusy) onOpenProject(project) },
                            modifier = Modifier
                                .fillMaxWidth()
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
                                            color = NavyContainer
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Apartment,
                                                contentDescription = null,
                                                tint = NavyPrimary,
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
                                        containerColor = if (isOwner) EmeraldContainer else CyanContainer,
                                        contentColor = if (isOwner) EmeraldSuccess else CyanSecondary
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
                                        onClick = { onOpenProject(project) },
                                        enabled = !isBusy,
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.testTag("open_project_button_${project.id}")
                                    ) {
                                        Text("Ingresar")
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

    if (showCreateBlankDialog) {
        CreateBlankProjectDialog(
            onDismiss = { showCreateBlankDialog = false },
            onConfirm = { projName, compName, compShort, compRif ->
                showCreateBlankDialog = false
                onCreateBlankProject(projName, compName, compShort, compRif)
            }
        )
    }

    if (showJoinCodeDialog) {
        var codeInput by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showJoinCodeDialog = false },
            title = { Text("Unirse a un Espacio") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Ingresa el código de invitación compartido por el administrador de tu organización.",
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
                    Text("Unirse")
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
                val code = if (cleaned.startsWith("NEXUS_INVITE:", ignoreCase = true)) {
                    cleaned.substringAfter(":").trim()
                } else {
                    cleaned
                }
                if (code.length >= 4) onJoinProjectByCode(code)
            }
        )
    }

    val target = adminTargetProject
    if (target != null) {
        val latestTarget = projects.firstOrNull { it.id == target.id } ?: target
        ProjectPinAdminDialog(
            workspace = latestTarget,
            canRestoreManserca = latestTarget.name.trim().equals("MANSERCA", ignoreCase = true) &&
                userEmail.equals("raykelopez@gmail.com", ignoreCase = true),
            onDismiss = { adminTargetProject = null },
            onSaveNewPin = { newPin -> onSetProjectPin(latestTarget, newPin) },
            onEditProject = { newName, newDesc ->
                onUpdateProjectMetadata(latestTarget, newName, newDesc)
                adminTargetProject = null
            },
            onRestoreManserca = {
                adminTargetProject = null
                onCreateOrReloadMansercaProject(latestTarget)
            },
            onDeleteProject = {
                adminTargetProject = null
                onDeleteProject(latestTarget)
            }
        )
    }
}

private enum class PinAdminStage { SETUP_PIN, VERIFY_PIN, UNLOCKED_MENU, EDIT_FORM, CHANGE_PIN, CONFIRM_RESTORE, CONFIRM_DELETE }

@Composable
private fun ProjectPinAdminDialog(
    workspace: SharedWorkspace,
    canRestoreManserca: Boolean,
    onDismiss: () -> Unit,
    onSaveNewPin: (String) -> Unit,
    onEditProject: (newName: String, newDescription: String) -> Unit,
    onRestoreManserca: () -> Unit,
    onDeleteProject: () -> Unit
) {
    var stage by remember(workspace.id, workspace.hasConfiguredPin()) {
        mutableStateOf(if (workspace.hasConfiguredPin()) PinAdminStage.VERIFY_PIN else PinAdminStage.SETUP_PIN)
    }
    var pinInput by remember { mutableStateOf("") }
    var pinConfirm by remember { mutableStateOf("") }
    var pinError by remember { mutableStateOf<String?>(null) }
    var nameInput by remember(workspace.id) { mutableStateOf(workspace.name) }
    var descInput by remember(workspace.id) { mutableStateOf(workspace.description) }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Rounded.Lock,
                contentDescription = null,
                tint = NavyPrimary
            )
        },
        title = {
            Text(
                when (stage) {
                    PinAdminStage.SETUP_PIN -> "Crear PIN de Seguridad"
                    PinAdminStage.VERIFY_PIN -> "Verificar PIN — ${workspace.name}"
                    PinAdminStage.UNLOCKED_MENU -> "Administrar ${workspace.name}"
                    PinAdminStage.EDIT_FORM -> "Editar Proyecto"
                    PinAdminStage.CHANGE_PIN -> "Cambiar PIN de Seguridad"
                    PinAdminStage.CONFIRM_RESTORE -> "Restaurar Datos Base"
                    PinAdminStage.CONFIRM_DELETE -> "Eliminar Proyecto"
                }
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                when (stage) {
                    PinAdminStage.SETUP_PIN, PinAdminStage.CHANGE_PIN -> {
                        Text(
                            text = if (stage == PinAdminStage.SETUP_PIN) {
                                "Antes de editar, restaurar o borrar '${workspace.name}', crea una clave de seguridad (PIN de 4 a 6 dígitos)."
                            } else {
                                "Ingresa tu nuevo PIN numérico de 4 a 6 dígitos para proteger este proyecto."
                            },
                            style = MaterialTheme.typography.bodySmall
                        )
                        OutlinedTextField(
                            value = pinInput,
                            onValueChange = {
                                if (it.length <= 6 && it.all(Char::isDigit)) {
                                    pinInput = it
                                    pinError = null
                                }
                            },
                            label = { Text("Nuevo PIN (4 a 6 dígitos)") },
                            visualTransformation = PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("project_pin_setup_input")
                        )
                        OutlinedTextField(
                            value = pinConfirm,
                            onValueChange = {
                                if (it.length <= 6 && it.all(Char::isDigit)) {
                                    pinConfirm = it
                                    pinError = null
                                }
                            },
                            label = { Text("Confirmar PIN") },
                            visualTransformation = PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("project_pin_confirm_input")
                        )
                        pinError?.let { Text(it, color = CrimsonDanger, style = MaterialTheme.typography.labelSmall) }
                    }

                    PinAdminStage.VERIFY_PIN -> {
                        Text(
                            text = "Ingresa el PIN de seguridad (4 a 6 dígitos) para desbloquear la edición, restauración o eliminación de este proyecto.",
                            style = MaterialTheme.typography.bodySmall
                        )
                        OutlinedTextField(
                            value = pinInput,
                            onValueChange = {
                                if (it.length <= 6 && it.all(Char::isDigit)) {
                                    pinInput = it
                                    pinError = null
                                }
                            },
                            label = { Text("PIN de Seguridad") },
                            visualTransformation = PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("project_pin_verify_input")
                        )
                        pinError?.let { Text(it, color = CrimsonDanger, style = MaterialTheme.typography.labelSmall) }
                    }

                    PinAdminStage.UNLOCKED_MENU -> {
                        StatusPill(
                            label = "PIN Verificado • Control de Propietario",
                            containerColor = EmeraldContainer,
                            contentColor = EmeraldSuccess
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
                                stage = PinAdminStage.CHANGE_PIN
                            },
                            modifier = Modifier.fillMaxWidth().testTag("pin_action_change_pin")
                        ) {
                            Icon(Icons.Rounded.Key, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Cambiar PIN de Seguridad")
                        }
                        if (canRestoreManserca) {
                            FilledTonalButton(
                                onClick = { stage = PinAdminStage.CONFIRM_RESTORE },
                                colors = ButtonDefaults.filledTonalButtonColors(
                                    containerColor = AmberContainer,
                                    contentColor = AmberTertiary
                                ),
                                modifier = Modifier.fillMaxWidth().testTag("pin_action_restore_project")
                            ) {
                                Icon(Icons.Rounded.Restore, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Restaurar Catálogos Base")
                            }
                        }
                        HorizontalDivider()
                        OutlinedButton(
                            onClick = { stage = PinAdminStage.CONFIRM_DELETE },
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = CrimsonDanger),
                            border = BorderStroke(1.dp, CrimsonDanger.copy(alpha = 0.5f)),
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

                    PinAdminStage.CONFIRM_RESTORE -> {
                        Surface(color = AmberContainer, shape = RoundedCornerShape(10.dp)) {
                            Text(
                                text = "ATENCIÓN: Esta acción restaurará los catálogos base, empresas, proveedores, trabajadores EPP y 82 maquinarias originales de '${workspace.name}'. Solo continúa si realmente deseas reiniciar la base.",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFF78350F),
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }

                    PinAdminStage.CONFIRM_DELETE -> {
                        Surface(color = CrimsonContainer, shape = RoundedCornerShape(10.dp)) {
                            Text(
                                text = "PELIGRO: Estás a punto de eliminar definitivamente el espacio '${workspace.name}' y sus códigos de invitación. Esta acción no se puede deshacer.",
                                style = MaterialTheme.typography.bodySmall,
                                color = CrimsonDanger,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            when (stage) {
                PinAdminStage.SETUP_PIN, PinAdminStage.CHANGE_PIN -> {
                    Button(
                        onClick = {
                            when {
                                !ProjectSecurityHelper.isValidPinFormat(pinInput) ->
                                    pinError = "El PIN debe tener entre 4 y 6 dígitos."
                                pinInput != pinConfirm ->
                                    pinError = "Los PIN ingresados no coinciden."
                                else -> {
                                    onSaveNewPin(pinInput)
                                    pinInput = ""
                                    pinConfirm = ""
                                    stage = PinAdminStage.UNLOCKED_MENU
                                }
                            }
                        },
                        modifier = Modifier.testTag("confirm_save_project_pin_button")
                    ) {
                        Text("Guardar PIN")
                    }
                }

                PinAdminStage.VERIFY_PIN -> {
                    Button(
                        onClick = {
                            if (workspace.verifyPin(pinInput)) {
                                pinInput = ""
                                pinError = null
                                stage = PinAdminStage.UNLOCKED_MENU
                            } else {
                                pinError = "PIN incorrecto. Intenta nuevamente."
                            }
                        },
                        modifier = Modifier.testTag("confirm_verify_project_pin_button")
                    ) {
                        Text("Desbloquear")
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

                PinAdminStage.CONFIRM_RESTORE -> {
                    Button(
                        onClick = onRestoreManserca,
                        colors = ButtonDefaults.buttonColors(containerColor = AmberTertiary)
                    ) {
                        Text("Sí, Restaurar")
                    }
                }

                PinAdminStage.CONFIRM_DELETE -> {
                    Button(
                        onClick = onDeleteProject,
                        colors = ButtonDefaults.buttonColors(containerColor = CrimsonDanger)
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
                    onClick = {
                        when (stage) {
                            PinAdminStage.EDIT_FORM,
                            PinAdminStage.CHANGE_PIN,
                            PinAdminStage.CONFIRM_RESTORE,
                            PinAdminStage.CONFIRM_DELETE -> stage = PinAdminStage.UNLOCKED_MENU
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

@Composable
private fun CreateBlankProjectDialog(
    onDismiss: () -> Unit,
    onConfirm: (
        projectName: String,
        firstCompanyName: String?,
        firstCompanyShortName: String?,
        firstCompanyRif: String?
    ) -> Unit
) {
    var projectName by remember { mutableStateOf("") }
    var companyName by remember { mutableStateOf("") }
    var companyShort by remember { mutableStateOf("") }
    var companyRif by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Nuevo Espacio Corporativo") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Configura una organización independiente en la nube. Si dejas los datos fiscales en blanco, crearemos automáticamente tu empresa inicial editable para que puedas guardar productos, clientes y notas de inmediato.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = projectName,
                    onValueChange = { projectName = it },
                    label = { Text("Nombre de la Organización / Proyecto *") },
                    placeholder = { Text("Ej. Corporación Horizonte") },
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
                        placeholder = { Text("HORIZONTE") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = companyRif,
                        onValueChange = { companyRif = it.uppercase() },
                        label = { Text("RIF") },
                        placeholder = { Text("J-12345678-9") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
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
                        companyRif.trim().ifBlank { null }
                    )
                },
                enabled = projectName.trim().length >= 2,
                modifier = Modifier.testTag("confirm_create_blank_project_button")
            ) {
                Text("Crear Espacio")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar") }
        }
    )
}
