package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Business
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Login
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.PrecisionManufacturing
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.credentials.CredentialManager
import com.example.R
import com.example.data.firebase.LocalLinkedOperator
import com.example.data.firebase.OperatorAccessManager
import com.example.data.firebase.attemptAutoSignIn
import com.example.data.firebase.onGoogleSignInClicked
import com.example.data.model.ErpUserRole
import com.example.ui.components.AsyncDrawableImage
import com.example.ui.theme.CyanSecondary
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.NavyPrimary
import com.example.ui.theme.NavyPrimaryDark
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AuthScreen(
    onAuthSuccess: () -> Unit
) {
    val context = LocalContext.current
    val windowInfo = LocalWindowInfo.current
    val scope = rememberCoroutineScope()
    val credentialManagerProvider = remember(context) { lazy { CredentialManager.create(context) } }

    var savedOperators by remember {
        mutableStateOf(OperatorAccessManager.getCachedProfilesOrNull().orEmpty())
    }
    // 0 = Usuario y Clave, 1 = Cuenta Google
    var authTab by remember { mutableIntStateOf(if (savedOperators.isNotEmpty()) 0 else 1) }
    var usernameInput by remember { mutableStateOf(savedOperators.firstOrNull()?.username.orEmpty()) }
    var passwordInput by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }

    var isLoading by remember { mutableStateOf(false) }
    var isCheckingSession by remember { mutableStateOf(savedOperators.isEmpty()) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var infoMessage by remember { mutableStateOf<String?>(null) }
    var showCreateLinkDialog by remember { mutableStateOf(false) }
    var autoSignInAttempted by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        val loaded = withContext(Dispatchers.IO) {
            OperatorAccessManager.listLocalProfiles(context)
        }
        savedOperators = loaded
        if (loaded.isNotEmpty()) {
            if (usernameInput.isBlank()) usernameInput = loaded.first().username
            authTab = 0
            isCheckingSession = false
        }
    }

    LaunchedEffect(windowInfo.isWindowFocused, savedOperators.isEmpty()) {
        if (!windowInfo.isWindowFocused || autoSignInAttempted) return@LaunchedEffect
        if (savedOperators.isNotEmpty()) {
            isCheckingSession = false
            return@LaunchedEffect
        }
        autoSignInAttempted = true
        // Let the window's SurfaceSyncGroup settle completely before invoking CredentialManager IPC.
        withFrameNanos { }
        withFrameNanos { }
        delay(650L)
        attemptAutoSignIn(
            context = context,
            credentialManager = credentialManagerProvider.value,
            onAuthSuccess = {
                isCheckingSession = false
                val uid = Firebase.auth.currentUser?.uid
                if (!uid.isNullOrBlank()) {
                    OperatorAccessManager.restoreActiveOperatorForUid(context, uid)
                }
                onAuthSuccess()
            },
            onUnauthenticated = {
                isCheckingSession = false
            },
            scope = scope
        )
    }

    fun finishWithGoogleAuth() {
        scope.launch {
            val uid = Firebase.auth.currentUser?.uid
            if (!uid.isNullOrBlank()) {
                OperatorAccessManager.syncCloudOperatorsToLocal(context)
                savedOperators = OperatorAccessManager.listLocalProfiles(context)
            }
            isLoading = false
            onAuthSuccess()
        }
    }

    fun signInWithLinkedOperator(matched: LocalLinkedOperator) {
        val currentUser = Firebase.auth.currentUser
        if (currentUser != null && currentUser.uid == matched.linkedGoogleUid) {
            OperatorAccessManager.setActiveOperator(context, matched)
            isLoading = false
            onAuthSuccess()
            return
        }
        infoMessage = "Verificando vínculo con Google (${matched.linkedGoogleEmail.ifBlank { matched.username }})..."
        attemptAutoSignIn(
            context = context,
            credentialManager = credentialManagerProvider.value,
            onAuthSuccess = {
                val signedUid = Firebase.auth.currentUser?.uid
                if (signedUid == matched.linkedGoogleUid) {
                    OperatorAccessManager.setActiveOperator(context, matched)
                    isLoading = false
                    onAuthSuccess()
                } else {
                    infoMessage = "Selecciona la cuenta Google vinculada (${matched.linkedGoogleEmail}) para completar el acceso."
                    onGoogleSignInClicked(
                        context = context,
                        credentialManager = credentialManagerProvider.value,
                        onAuthSuccess = {
                            val newUid = Firebase.auth.currentUser?.uid
                            if (newUid == matched.linkedGoogleUid) {
                                OperatorAccessManager.setActiveOperator(context, matched)
                                finishWithGoogleAuth()
                            } else {
                                isLoading = false
                                infoMessage = null
                                errorMessage = "La cuenta Google elegida no coincide con la vinculada a @${matched.username} (${matched.linkedGoogleEmail})."
                            }
                        },
                        onAuthError = { msg ->
                            isLoading = false
                            infoMessage = null
                            errorMessage = msg
                        },
                        scope = scope,
                        onAuthCancelled = {
                            isLoading = false
                            infoMessage = null
                        }
                    )
                }
            },
            onUnauthenticated = {
                infoMessage = "Confirma en Google la cuenta vinculada (${matched.linkedGoogleEmail}) para activar la nube."
                onGoogleSignInClicked(
                    context = context,
                    credentialManager = credentialManagerProvider.value,
                    onAuthSuccess = {
                        val signedUid = Firebase.auth.currentUser?.uid
                        if (signedUid == matched.linkedGoogleUid) {
                            OperatorAccessManager.setActiveOperator(context, matched)
                            finishWithGoogleAuth()
                        } else {
                            isLoading = false
                            infoMessage = null
                            errorMessage = "Debes elegir el correo vinculado a @${matched.username} (${matched.linkedGoogleEmail})."
                        }
                    },
                    onAuthError = { msg ->
                        isLoading = false
                        infoMessage = null
                        errorMessage = msg
                    },
                    scope = scope,
                    onAuthCancelled = {
                        isLoading = false
                        infoMessage = null
                    }
                )
            },
            scope = scope
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFF071527),
                        NavyPrimaryDark,
                        Color(0xFF0F2D4E)
                    )
                )
            )
            .drawWithCache {
                val topCenter = Offset(size.width * 0.85f, size.height * 0.14f)
                val topRadius = (size.width * 0.72f).coerceAtLeast(1f)
                val topBrush = Brush.radialGradient(
                    colors = listOf(CyanSecondary.copy(alpha = 0.24f), Color.Transparent),
                    center = topCenter,
                    radius = topRadius
                )
                val bottomCenter = Offset(size.width * 0.12f, size.height * 0.82f)
                val bottomRadius = (size.width * 0.65f).coerceAtLeast(1f)
                val bottomBrush = Brush.radialGradient(
                    colors = listOf(EmeraldSuccess.copy(alpha = 0.14f), Color.Transparent),
                    center = bottomCenter,
                    radius = bottomRadius
                )
                onDrawBehind {
                    drawCircle(brush = topBrush, center = topCenter, radius = topRadius)
                    drawCircle(brush = bottomBrush, center = bottomCenter, radius = bottomRadius)
                }
            }
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Column(
                modifier = Modifier.widthIn(max = 460.dp).fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Surface(
                    shape = CircleShape,
                    color = CyanSecondary.copy(alpha = 0.18f),
                    border = BorderStroke(1.dp, Color(0xFF38BDF8).copy(alpha = 0.45f))
                ) {
                    Text(
                        text = "SUITE ERP CORPORATIVA EN LA NUBE",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFFBAE6FD),
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.2.sp,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                    )
                }

                Spacer(Modifier.height(16.dp))

                Surface(
                    shape = RoundedCornerShape(26.dp),
                    color = Color.White.copy(alpha = 0.10f),
                    border = BorderStroke(1.5.dp, Color.White.copy(alpha = 0.25f))
                ) {
                    AsyncDrawableImage(
                        resId = R.drawable.ic_nexuserp_logo_1797336877690,
                        contentDescription = "Logotipo de NexusERP",
                        maxDimPx = 192,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .padding(6.dp)
                            .size(76.dp)
                            .clip(RoundedCornerShape(20.dp))
                    )
                }

                Spacer(Modifier.height(14.dp))

                Text(
                    text = "NexusERP",
                    style = MaterialTheme.typography.displaySmall,
                    color = Color.White,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = (-0.5).sp
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Gestión Empresarial Integral Multiempresa",
                    style = MaterialTheme.typography.titleMedium,
                    color = Color(0xFF7DD3FC),
                    fontWeight = FontWeight.Medium,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Centraliza inventarios, compras inteligentes, finanzas, talento humano y activos en una sola plataforma.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFFCBD5E1),
                    textAlign = TextAlign.Center
                )

                Spacer(Modifier.height(18.dp))

                // Mode Switcher: Usuario y Clave vs Cuenta Google
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color.White.copy(alpha = 0.08f),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilterChip(
                                selected = authTab == 0,
                                onClick = {
                                    authTab = 0
                                    errorMessage = null
                                },
                                label = { Text("Usuario y Clave", fontWeight = FontWeight.SemiBold) },
                                leadingIcon = { Icon(Icons.Rounded.Key, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = CyanSecondary,
                                    selectedLabelColor = Color.White,
                                    selectedLeadingIconColor = Color.White,
                                    labelColor = Color(0xFFE2E8F0)
                                ),
                                modifier = Modifier.weight(1f).testTag("auth_tab_operator")
                            )
                            FilterChip(
                                selected = authTab == 1,
                                onClick = {
                                    authTab = 1
                                    errorMessage = null
                                },
                                label = { Text("Cuenta Google", fontWeight = FontWeight.SemiBold) },
                                leadingIcon = { Icon(Icons.Rounded.Login, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = Color.White,
                                    selectedLabelColor = NavyPrimaryDark,
                                    selectedLeadingIconColor = CyanSecondary,
                                    labelColor = Color(0xFFE2E8F0)
                                ),
                                modifier = Modifier.weight(1f).testTag("auth_tab_google")
                            )
                        }

                        if (errorMessage != null) {
                            Surface(
                                color = Color(0xFF7F1D1D),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = errorMessage!!,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color(0xFFFECACA),
                                    modifier = Modifier.padding(12.dp)
                                )
                            }
                        }
                        if (infoMessage != null) {
                            Surface(
                                color = Color(0xFF0C4A6E),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = infoMessage!!,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color(0xFFBAE6FD),
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        }

                        if (authTab == 0) {
                            if (savedOperators.isNotEmpty()) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    savedOperators.forEach { op ->
                                        FilterChip(
                                            selected = usernameInput.equals(op.username, ignoreCase = true),
                                            onClick = {
                                                usernameInput = op.username
                                                errorMessage = null
                                            },
                                            label = { Text("@${op.username} (${op.roleEnum().shortLabel})") },
                                            colors = FilterChipDefaults.filterChipColors(
                                                selectedContainerColor = Color(0xFF0369A1),
                                                selectedLabelColor = Color.White,
                                                labelColor = Color(0xFFBAE6FD)
                                            )
                                        )
                                    }
                                }
                            } else {
                                Text(
                                    text = "Vincula tu usuario y clave una vez con tu correo Google para entrar rápido desde aquí.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color(0xFFBAE6FD)
                                )
                            }

                            val fieldColors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = Color.White,
                                unfocusedTextColor = Color.White,
                                focusedBorderColor = Color(0xFF38BDF8),
                                unfocusedBorderColor = Color.White.copy(alpha = 0.28f),
                                focusedLabelColor = Color(0xFF7DD3FC),
                                unfocusedLabelColor = Color(0xFFCBD5E1),
                                cursorColor = Color(0xFF38BDF8)
                            )

                            OutlinedTextField(
                                value = usernameInput,
                                onValueChange = { usernameInput = it },
                                label = { Text("Usuario (ej. jperez)") },
                                leadingIcon = { Icon(Icons.Rounded.Person, contentDescription = null, tint = Color(0xFF7DD3FC)) },
                                singleLine = true,
                                colors = fieldColors,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("operator_username_input")
                            )

                            OutlinedTextField(
                                value = passwordInput,
                                onValueChange = { passwordInput = it },
                                label = { Text("Clave o PIN") },
                                leadingIcon = { Icon(Icons.Rounded.Key, contentDescription = null, tint = Color(0xFF7DD3FC)) },
                                trailingIcon = {
                                    IconButton(onClick = { showPassword = !showPassword }) {
                                        Icon(
                                            imageVector = if (showPassword) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                            contentDescription = if (showPassword) "Ocultar clave" else "Ver clave",
                                            tint = Color(0xFFCBD5E1)
                                        )
                                    }
                                },
                                visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                                singleLine = true,
                                colors = fieldColors,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("operator_password_input")
                            )

                            Button(
                                onClick = {
                                    errorMessage = null
                                    infoMessage = null
                                    val verified = OperatorAccessManager.verifyLocalCredentials(
                                        context = context,
                                        rawUsername = usernameInput,
                                        rawPassword = passwordInput
                                    )
                                    verified.onSuccess { matched ->
                                        isLoading = true
                                        signInWithLinkedOperator(matched)
                                    }.onFailure { err ->
                                        errorMessage = err.message ?: "Credenciales inválidas."
                                    }
                                },
                                enabled = !isLoading && !isCheckingSession,
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = CyanSecondary,
                                    contentColor = Color.White
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(52.dp)
                                    .testTag("operator_login_button")
                            ) {
                                if (isLoading || isCheckingSession) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(20.dp),
                                        strokeWidth = 2.5.dp,
                                        color = Color.White
                                    )
                                    Spacer(Modifier.width(10.dp))
                                    Text(if (isCheckingSession) "Verificando sesión..." else "Ingresando...")
                                } else {
                                    Icon(Icons.Rounded.Login, contentDescription = "Ingresar con usuario")
                                    Spacer(Modifier.width(8.dp))
                                    Text("Ingresar con Usuario y Clave", fontWeight = FontWeight.Bold)
                                }
                            }
                        } else {
                            Text(
                                text = "Inicia directamente con tu cuenta Google corporativa para sincronizar tus proyectos en la nube.",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFFCBD5E1)
                            )
                            Button(
                                onClick = {
                                    errorMessage = null
                                    infoMessage = null
                                    isLoading = true
                                    OperatorAccessManager.clearActiveOperator(context)
                                    onGoogleSignInClicked(
                                        context = context,
                                        credentialManager = credentialManagerProvider.value,
                                        onAuthSuccess = { finishWithGoogleAuth() },
                                        onAuthError = { msg ->
                                            isLoading = false
                                            errorMessage = msg
                                        },
                                        scope = scope,
                                        onAuthCancelled = { isLoading = false }
                                    )
                                },
                                enabled = !isLoading && !isCheckingSession,
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Color.White,
                                    contentColor = NavyPrimaryDark
                                ),
                                elevation = ButtonDefaults.buttonElevation(defaultElevation = 4.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(54.dp)
                                    .testTag("google_sign_in_button")
                            ) {
                                if (isLoading || isCheckingSession) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(22.dp),
                                        strokeWidth = 2.5.dp,
                                        color = NavyPrimary
                                    )
                                    Spacer(Modifier.width(12.dp))
                                    Text(
                                        text = if (isCheckingSession) "Verificando sesión..." else "Conectando...",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Rounded.Login,
                                        contentDescription = "Continuar con Google",
                                        tint = CyanSecondary
                                    )
                                    Spacer(Modifier.width(10.dp))
                                    Text(
                                        text = "Continuar con Google",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))

                OutlinedButton(
                    onClick = { showCreateLinkDialog = true },
                    enabled = !isLoading && !isCheckingSession,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, Color(0xFF38BDF8).copy(alpha = 0.65f)),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFBAE6FD)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("create_link_operator_button")
                ) {
                    Icon(Icons.Rounded.PersonAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Crear Usuario y Vincular con Google", fontWeight = FontWeight.SemiBold)
                }

                Spacer(Modifier.height(18.dp))

                // 2x2 Executive Capabilities Grid
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        CommercialCapabilityCard(
                            icon = Icons.Rounded.Business,
                            accent = Color(0xFF38BDF8),
                            title = "Multiempresa y Fiscal",
                            subtitle = "Empresas ilimitadas, tasa BCV, CxP y retenciones IVA.",
                            modifier = Modifier.weight(1f)
                        )
                        CommercialCapabilityCard(
                            icon = Icons.Rounded.Inventory2,
                            accent = Color(0xFF34D399),
                            title = "Kardex y MRP",
                            subtitle = "Almacenes aislados, notas PDF, retornos y proyección.",
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        CommercialCapabilityCard(
                            icon = Icons.Rounded.AutoAwesome,
                            accent = Color(0xFFFBBF24),
                            title = "Compras e IA",
                            subtitle = "Cotizador por lotes, análisis logístico y aprobaciones.",
                            modifier = Modifier.weight(1f)
                        )
                        CommercialCapabilityCard(
                            icon = Icons.Rounded.PrecisionManufacturing,
                            accent = Color(0xFFA78BFA),
                            title = "EPP y Maquinaria",
                            subtitle = "Dotaciones LOPCYMAT, flota con QR y cronogramas.",
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                Spacer(Modifier.height(14.dp))

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Shield,
                        contentDescription = "Seguridad empresarial",
                        tint = Color(0xFF7DD3FC),
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "Acceso cifrado vinculado a Google • Sincronización en tiempo real",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFFCBD5E1)
                    )
                }
            }
        }
    }

    if (showCreateLinkDialog) {
        CreateAndLinkOperatorDialog(
            onDismiss = { showCreateLinkDialog = false },
            onLinkComplete = { newOp ->
                savedOperators = OperatorAccessManager.listLocalProfiles(context)
                usernameInput = newOp.username
                passwordInput = ""
                showCreateLinkDialog = false
                onAuthSuccess()
            },
            credentialManager = credentialManagerProvider.value
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CreateAndLinkOperatorDialog(
    credentialManager: CredentialManager,
    onDismiss: () -> Unit,
    onLinkComplete: (LocalLinkedOperator) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var displayName by remember { mutableStateOf("") }
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var selectedRole by remember { mutableStateOf(ErpUserRole.GERENCIA) }
    var isLinking by remember { mutableStateOf(false) }
    var dialogError by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = { if (!isLinking) onDismiss() },
        icon = { Icon(Icons.Rounded.Link, contentDescription = null, tint = CyanSecondary) },
        title = { Text("Crear Usuario y Vincular con Google", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    "Crea tu usuario y clave interna para acceder más rápido. Al pulsar vincular confirmarás tu correo Google donde se respaldan tus proyectos.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (dialogError != null) {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            text = dialogError!!,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }
                OutlinedTextField(
                    value = displayName,
                    onValueChange = { displayName = it },
                    label = { Text("Nombre completo *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("link_op_fullname_input")
                )
                OutlinedTextField(
                    value = username,
                    onValueChange = { username = it.lowercase() },
                    label = { Text("Usuario (ej. jperez) *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("link_op_username_input")
                )
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text("Clave / PIN (mín. 4 caracteres) *") },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("link_op_password_input")
                )
                OutlinedTextField(
                    value = confirmPassword,
                    onValueChange = { confirmPassword = it },
                    label = { Text("Confirmar clave *") },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("link_op_confirm_input")
                )
                Text("Cargo predeterminado:", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    ErpUserRole.entries.forEach { role ->
                        FilterChip(
                            selected = selectedRole == role,
                            onClick = { selectedRole = role },
                            label = { Text(role.shortLabel) }
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val cleanName = displayName.trim()
                    val cleanUser = OperatorAccessManager.normalizeUsername(username)
                    when {
                        cleanName.length < 2 -> dialogError = "Ingresa tu nombre completo."
                        !OperatorAccessManager.isValidUsername(username) ->
                            dialogError = "El usuario debe tener 3 a 32 caracteres (letras, números, punto o guion)."
                        !OperatorAccessManager.isValidPassword(password) ->
                            dialogError = "La clave debe tener entre 4 y 32 caracteres."
                        password != confirmPassword ->
                            dialogError = "Las claves no coinciden."
                        else -> {
                            dialogError = null
                            isLinking = true
                            val saveBlock: () -> Unit = {
                                scope.launch {
                                    val res = OperatorAccessManager.linkAndSaveOperatorToCloud(
                                        context = context,
                                        rawUsername = cleanUser,
                                        displayName = cleanName,
                                        rawPassword = password,
                                        preferredRole = selectedRole
                                    )
                                    res.onSuccess { created ->
                                        isLinking = false
                                        onLinkComplete(created)
                                    }.onFailure { err ->
                                        isLinking = false
                                        dialogError = err.message ?: "No se pudo guardar el vínculo."
                                    }
                                }
                            }
                            if (Firebase.auth.currentUser != null) {
                                saveBlock()
                            } else {
                                onGoogleSignInClicked(
                                    context = context,
                                    credentialManager = credentialManager,
                                    onAuthSuccess = { saveBlock() },
                                    onAuthError = { msg ->
                                        isLinking = false
                                        dialogError = msg
                                    },
                                    scope = scope,
                                    onAuthCancelled = {
                                        isLinking = false
                                    }
                                )
                            }
                        }
                    }
                },
                enabled = !isLinking,
                modifier = Modifier.testTag("link_op_submit_button")
            ) {
                if (isLinking) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = Color.White)
                    Spacer(Modifier.width(8.dp))
                    Text("Vinculando...")
                } else {
                    Text("Crear y Vincular con Google")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isLinking) {
                Text("Cancelar")
            }
        }
    )
}

@Composable
private fun CommercialCapabilityCard(
    icon: ImageVector,
    accent: Color,
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = Color.White.copy(alpha = 0.08f),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Surface(
                color = accent.copy(alpha = 0.20f),
                shape = RoundedCornerShape(10.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = accent,
                    modifier = Modifier
                        .padding(8.dp)
                        .size(20.dp)
                )
            }
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                color = Color.White,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = Color(0xFFCBD5E1),
                lineHeight = 16.sp
            )
        }
    }
}
