package com.kalpe.app.ui.screens

import com.kalpe.app.ui.theme.kalpeColors
import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Gavel
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PrivacyTip
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.kalpe.app.BuildConfig
import com.kalpe.app.data.firebase.KalpeCloudFunctionsClient
import com.kalpe.app.data.notifications.FcmTokenManager
import com.kalpe.app.data.util.DeviceLocationHelper
import com.kalpe.app.ui.components.StatusPill
import com.kalpe.app.ui.theme.CrimsonContainer
import com.kalpe.app.ui.theme.CrimsonDanger
import com.kalpe.app.ui.theme.CyanContainer
import com.kalpe.app.ui.theme.CyanSecondary
import com.kalpe.app.ui.theme.EmeraldContainer
import com.kalpe.app.ui.theme.EmeraldSuccess
import com.kalpe.app.ui.theme.NavyContainer
import com.kalpe.app.ui.theme.NavyPrimary
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LegalPrivacyScreen(
    userEmail: String,
    onNavigateBack: () -> Unit,
    onAccountDeleted: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    var notificationsGranted by remember {
        mutableStateOf(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED
            } else {
                true
            }
        )
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        notificationsGranted = granted
        scope.launch {
            if (granted) {
                FcmTokenManager.registerCurrentDeviceToken(context.applicationContext, forceRetry = true)
                snackbarHostState.showSnackbar("Notificaciones push activadas en este dispositivo.")
            } else {
                snackbarHostState.showSnackbar("Permiso de notificaciones denegado. Puedes activarlo en Ajustes del sistema.")
            }
        }
    }

    var locationGranted by remember {
        mutableStateOf(DeviceLocationHelper.hasLocationPermission(context))
    }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val granted = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        locationGranted = granted
        scope.launch {
            if (granted) {
                snackbarHostState.showSnackbar("Ubicación GPS en tiempo real habilitada para Transporte y Mapas.")
            } else {
                snackbarHostState.showSnackbar("Permiso de ubicación denegado. Puedes activarlo en Ajustes del sistema.")
            }
        }
    }

    var showDeleteStepOne by remember { mutableStateOf(false) }
    var showDeleteStepTwo by remember { mutableStateOf(false) }
    var deleteConfirmationInput by remember { mutableStateOf("") }
    var isDeletingAccount by remember { mutableStateOf(false) }

    BackHandler(enabled = !isDeletingAccount) {
        onNavigateBack()
    }

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "Privacidad, Legal y Cuenta",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Kálpe v${BuildConfig.VERSION_NAME} • Cumplimiento Google Play",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = onNavigateBack,
                        enabled = !isDeletingAccount,
                        modifier = Modifier.testTag("legal_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Volver"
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
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 640.dp),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                item {
                    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Surface(shape = RoundedCornerShape(10.dp), color = kalpeColors.navyContainer) {
                                    Icon(
                                        imageVector = Icons.Rounded.NotificationsActive,
                                        contentDescription = null,
                                        tint = kalpeColors.navy,
                                        modifier = Modifier.padding(8.dp).size(22.dp)
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Notificaciones Push (FCM)",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "Alertas en tiempo real de órdenes B2B, cotizaciones RFQ, aprobaciones de compra y accesos.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                StatusPill(
                                    label = if (notificationsGranted) "Activas" else "Inactivas",
                                    containerColor = if (notificationsGranted) kalpeColors.successContainer else kalpeColors.slateContainer,
                                    contentColor = if (notificationsGranted) kalpeColors.success else kalpeColors.slate
                                )
                            }
                            if (!notificationsGranted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                FilledTonalButton(
                                    onClick = {
                                        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .testTag("legal_enable_notifications_button")
                                ) {
                                    Text("Activar Notificaciones Push")
                                }
                            }
                        }
                    }
                }

                item {
                    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Surface(shape = RoundedCornerShape(10.dp), color = kalpeColors.slateContainer) {
                                    Icon(
                                        imageVector = Icons.Rounded.MyLocation,
                                        contentDescription = null,
                                        tint = kalpeColors.navy,
                                        modifier = Modifier.padding(8.dp).size(22.dp)
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Ubicación GPS en Tiempo Real (Primer Plano)",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "Solo se utiliza en primer plano cuando un chofer o operador comparte su ruta activa en Transporte y Mapas.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                StatusPill(
                                    label = if (locationGranted) "Activa" else "Inactiva",
                                    containerColor = if (locationGranted) kalpeColors.successContainer else kalpeColors.slateContainer,
                                    contentColor = if (locationGranted) kalpeColors.success else kalpeColors.slate
                                )
                            }
                            if (!locationGranted) {
                                FilledTonalButton(
                                    onClick = {
                                        locationPermissionLauncher.launch(
                                            arrayOf(
                                                Manifest.permission.ACCESS_COARSE_LOCATION,
                                                Manifest.permission.ACCESS_FINE_LOCATION
                                            )
                                        )
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .testTag("legal_enable_location_button")
                                ) {
                                    Text("Permitir Ubicación en Tiempo Real")
                                }
                            }
                        }
                    }
                }

                item {
                    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Surface(shape = RoundedCornerShape(10.dp), color = kalpeColors.successContainer) {
                                    Icon(
                                        imageVector = Icons.Rounded.Security,
                                        contentDescription = null,
                                        tint = kalpeColors.success,
                                        modifier = Modifier.padding(8.dp).size(22.dp)
                                    )
                                }
                                Text(
                                    text = "Política de Privacidad y Aislamiento ERP",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Text(
                                text = "• Aislamiento estricto: tus costos internos (costo promedio USD), inventario privado, nómina, márgenes y cartera de clientes privados nunca se comparten ni se exponen en Kálpe Market.\n" +
                                    "• Seguridad en la nube: cada espacio corporativo aplica reglas Zero-Trust por rol y cifrado en tránsito (TLS) y en reposo en Google Cloud / Firebase.\n" +
                                    "• Permisos mínimos: Kálpe utiliza el selector de fotos del sistema sin pedir acceso amplio al almacenamiento, y nunca solicita ubicación en segundo plano.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                item {
                    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Surface(shape = RoundedCornerShape(10.dp), color = kalpeColors.slateContainer) {
                                    Icon(
                                        imageVector = Icons.Rounded.Gavel,
                                        contentDescription = null,
                                        tint = kalpeColors.slate,
                                        modifier = Modifier.padding(8.dp).size(22.dp)
                                    )
                                }
                                Text(
                                    text = "Términos de Servicio — Kálpe ERP y Market",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Text(
                                text = "• Kálpe provee herramientas digitales de gestión empresarial (ERP) e intermediación tecnológica B2B (Kálpe Market).\n" +
                                    "• Cada empresa u organización es responsable de la veracidad de sus documentos fiscales, inventario, nómina y acuerdos comerciales con terceros.\n" +
                                    "• El Kálpe Trust Score se calcula automáticamente en el servidor según entregas completadas, puntualidad y verificación administrativa.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                item {
                    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Surface(shape = RoundedCornerShape(10.dp), color = kalpeColors.navyContainer) {
                                    Icon(
                                        imageVector = Icons.Rounded.PrivacyTip,
                                        contentDescription = null,
                                        tint = kalpeColors.navy,
                                        modifier = Modifier.padding(8.dp).size(22.dp)
                                    )
                                }
                                Column {
                                    Text(
                                        text = "Datos de la Cuenta",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = userEmail.ifBlank { "Cuenta autenticada con Google" },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            HorizontalDivider()
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Lock,
                                    contentDescription = null,
                                    tint = kalpeColors.danger,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = "Eliminación Permanente de Cuenta y Datos",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = kalpeColors.danger
                                )
                            }
                            Text(
                                text = "Puedes solicitar la eliminación definitiva de tu cuenta Kálpe, tus espacios personales, tus perfiles de proveedor, publicaciones, archivos subidos y tokens de notificación en cualquier momento.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            OutlinedButton(
                                onClick = { showDeleteStepOne = true },
                                enabled = !isDeletingAccount,
                                border = BorderStroke(1.dp, CrimsonDanger),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = kalpeColors.danger),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("legal_request_delete_account_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DeleteForever,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text("Eliminar mi cuenta y datos")
                            }
                        }
                    }
                }
            }
        }
    }

    if (showDeleteStepOne) {
        AlertDialog(
            onDismissRequest = { showDeleteStepOne = false },
            icon = {
                Surface(shape = RoundedCornerShape(12.dp), color = kalpeColors.dangerContainer) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteForever,
                        contentDescription = null,
                        tint = kalpeColors.danger,
                        modifier = Modifier.padding(10.dp).size(24.dp)
                    )
                }
            },
            title = { Text("¿Deseas eliminar tu cuenta Kálpe?") },
            text = {
                Text(
                    "Esta acción es irreversible y eliminará de forma permanente:\n" +
                        "• Tu cuenta de autenticación en Kálpe.\n" +
                        "• Tus datos personales, tokens push y archivos multimedia propios.\n" +
                        "• Espacios corporativos donde seas el único miembro.\n" +
                        "• Tus perfiles de proveedor y publicaciones en Kálpe Market.\n\n" +
                        "Los espacios compartidos con otros usuarios se conservarán sin tu membresía."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteStepOne = false
                        deleteConfirmationInput = ""
                        showDeleteStepTwo = true
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonDanger),
                    modifier = Modifier.testTag("delete_account_step1_continue")
                ) {
                    Text("Continuar")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteStepOne = false }) {
                    Text("Cancelar")
                }
            }
        )
    }

    if (showDeleteStepTwo) {
        val isWordValid = deleteConfirmationInput.trim().equals("ELIMINAR", ignoreCase = true)
        AlertDialog(
            onDismissRequest = {
                if (!isDeletingAccount) showDeleteStepTwo = false
            },
            title = { Text("Confirmación final requerida") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Escribe ELIMINAR en el campo inferior para confirmar el borrado definitivo de tu cuenta.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedTextField(
                        value = deleteConfirmationInput,
                        onValueChange = { deleteConfirmationInput = it },
                        label = { Text("Escribe ELIMINAR") },
                        singleLine = true,
                        enabled = !isDeletingAccount,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("delete_account_confirm_input")
                    )
                    if (isDeletingAccount) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            Text(
                                text = "Eliminando datos en la nube...",
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        isDeletingAccount = true
                        scope.launch {
                            val result = KalpeCloudFunctionsClient.deleteUserAccountData("ELIMINAR")
                            isDeletingAccount = false
                            if (result.isSuccess) {
                                showDeleteStepTwo = false
                                onAccountDeleted()
                            } else {
                                showDeleteStepTwo = false
                                snackbarHostState.showSnackbar(
                                    result.exceptionOrNull()?.localizedMessage
                                        ?: "No se pudo completar el borrado. Verifica el despliegue de Cloud Functions."
                                )
                            }
                        }
                    },
                    enabled = isWordValid && !isDeletingAccount,
                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonDanger),
                    modifier = Modifier.testTag("delete_account_final_confirm_button")
                ) {
                    Text("Eliminar definitivamente")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showDeleteStepTwo = false },
                    enabled = !isDeletingAccount
                ) {
                    Text("Cancelar")
                }
            }
        )
    }
}
