package com.kalpe.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import com.kalpe.app.data.firebase.FirestoreProvider
import com.kalpe.app.data.firebase.KalpeTelemetry
import com.kalpe.app.data.firebase.OperatorAccessManager
import com.kalpe.app.data.firebase.configureAppCheck
import com.kalpe.app.data.firebase.signOut
import com.kalpe.app.data.notifications.FcmTokenManager
import com.kalpe.app.data.notifications.KalpeNotificationChannels
import com.kalpe.app.data.repository.DepartmentRepository
import com.kalpe.app.data.repository.EppMachineryRepository
import com.kalpe.app.data.repository.ErpRepository
import com.kalpe.app.data.repository.FinanceAuditRepository
import com.kalpe.app.data.repository.TeamWorkspaceRepository
import com.kalpe.app.data.repository.V3OperationsRepository
import com.kalpe.app.data.repository.WorkspaceSession
import com.kalpe.app.ui.ErpAppShell
import com.kalpe.app.ui.screens.AuthScreen
import com.kalpe.app.viewmodel.DistributionViewModel
import com.kalpe.app.viewmodel.IndustrialViewModel
import com.kalpe.app.ui.theme.CyanSecondary
import com.kalpe.app.ui.theme.NavyPrimaryDark
import com.kalpe.app.ui.theme.KalpeTheme
import com.kalpe.app.viewmodel.ErpViewModel
import com.kalpe.app.viewmodel.MarketViewModel
import com.kalpe.app.viewmodel.PosViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Initialize Firebase App Check before setContent and before any FirebaseAuth/Firestore/AI access.
        configureAppCheck(this, intent)
        enableEdgeToEdge()

        setContent {
            KalpeTheme {
                KalpeRoot(
                    onClearActivityViewModels = { viewModelStore.clear() }
                )
            }
        }
    }
}

private sealed interface RootAuthState {
    data object Initializing : RootAuthState
    data object SigningOut : RootAuthState
    data object SignedOut : RootAuthState
    data class InitError(val message: String) : RootAuthState
    data class SignedIn(val user: FirebaseUser, val sessionNonce: Int) : RootAuthState
}

@Composable
private fun KalpeRoot(
    onClearActivityViewModels: () -> Unit
) {
    val context = LocalContext.current
    val appContext = context.applicationContext
    val scope = rememberCoroutineScope()
    val credentialManagerProvider = remember(context) { lazy { CredentialManager.create(context) } }

    var sessionNonce by remember { mutableStateOf(1) }
    var initRetryTick by remember { mutableStateOf(0) }
    var authState by remember { mutableStateOf<RootAuthState>(RootAuthState.Initializing) }
    var firebaseAuth by remember { mutableStateOf<FirebaseAuth?>(null) }

    // Allow the initial window frame to render cleanly with a hard timeout so cold start
    // can never stall if frame delivery or Firebase Play Services initialization delays.
    LaunchedEffect(initRetryTick) {
        authState = RootAuthState.Initializing
        withTimeoutOrNull(250L) { withFrameNanos { } }
        delay(60L)
        try {
            val resolvedAuth = withTimeout(12_000L) {
                withContext(Dispatchers.IO) {
                    val auth = Firebase.auth
                    // Warm the named Firestore instance and operator prefs on IO thread so UI never blocks main thread.
                    FirestoreProvider.get(appContext)
                    OperatorAccessManager.preloadLocalProfiles(appContext)
                    auth
                }
            }
            firebaseAuth = resolvedAuth
            val user = resolvedAuth.currentUser
            authState = if (user != null) {
                RootAuthState.SignedIn(user, sessionNonce)
            } else {
                RootAuthState.SignedOut
            }
        } catch (ce: kotlinx.coroutines.CancellationException) {
            if (ce is kotlinx.coroutines.TimeoutCancellationException) {
                KalpeTelemetry.recordNonFatal("MainActivityInitTimeout", ce)
                authState = RootAuthState.InitError(
                    "Tiempo de espera agotado al iniciar Kálpe. Verifica tu conexión e intenta de nuevo."
                )
            } else {
                throw ce
            }
        } catch (e: Exception) {
            KalpeTelemetry.recordNonFatal("MainActivityInit", e)
            authState = RootAuthState.InitError(
                com.kalpe.app.data.util.ErpErrorFormatter.format(e, "inicializar los servicios en la nube de Kálpe")
            )
        }
    }

    val currentAuthState by rememberUpdatedState(authState)

    DisposableEffect(firebaseAuth) {
        val auth = firebaseAuth ?: return@DisposableEffect onDispose {}
        val listener = FirebaseAuth.AuthStateListener { updated ->
            val current = currentAuthState
            if (current is RootAuthState.SigningOut) return@AuthStateListener
            val user = updated.currentUser
            if (user != null) {
                if (current !is RootAuthState.SignedIn || current.user.uid != user.uid) {
                    sessionNonce += 1
                    authState = RootAuthState.SignedIn(user, sessionNonce)
                }
            } else if (current !is RootAuthState.SignedOut) {
                onClearActivityViewModels()
                sessionNonce += 1
                authState = RootAuthState.SignedOut
            }
        }
        auth.addAuthStateListener(listener)
        onDispose { auth.removeAuthStateListener(listener) }
    }

    when (val state = authState) {
        RootAuthState.Initializing, RootAuthState.SigningOut -> {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color(0xFF071527), NavyPrimaryDark, Color(0xFF0F2D4E))
                        )
                    ),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(32.dp),
                        color = CyanSecondary,
                        strokeWidth = 3.dp
                    )
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = if (state is RootAuthState.SigningOut) {
                            "Cerrando sesión de forma segura..."
                        } else {
                            "Iniciando Kálpe..."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White
                    )
                }
            }
        }

        is RootAuthState.InitError -> {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color(0xFF071527), NavyPrimaryDark, Color(0xFF0F2D4E))
                        )
                    ),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = "Error al iniciar Kálpe",
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = state.message,
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFFCBD5E1)
                    )
                    Spacer(Modifier.height(16.dp))
                    androidx.compose.material3.Button(
                        onClick = { initRetryTick += 1 }
                    ) {
                        Text("Reintentar")
                    }
                }
            }
        }

        RootAuthState.SignedOut -> {
            AuthScreen(
                onAuthSuccess = {
                    val user = runCatching { (firebaseAuth ?: Firebase.auth).currentUser }.getOrNull()
                    val current = authState
                    if (user != null) {
                        if (current !is RootAuthState.SignedIn || current.user.uid != user.uid) {
                            sessionNonce += 1
                            authState = RootAuthState.SignedIn(user, sessionNonce)
                        }
                    } else if (current !is RootAuthState.SignedOut) {
                        authState = RootAuthState.SignedOut
                    }
                }
            )
        }

        is RootAuthState.SignedIn -> {
            val uid = state.user.uid
            val nonce = state.sessionNonce
            val vmKey = "${uid}_$nonce"

            val notificationPermLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.RequestPermission()
            ) { granted ->
                if (granted) {
                    scope.launch(Dispatchers.IO) {
                        FcmTokenManager.registerCurrentDeviceToken(appContext, forceRetry = true)
                    }
                }
            }

            LaunchedEffect(uid) {
                withContext(Dispatchers.IO) {
                    KalpeTelemetry.initializeForUser(uid, null)
                    KalpeNotificationChannels.ensureChannels(appContext)
                    if (FcmTokenManager.hasNotificationPermission(appContext)) {
                        FcmTokenManager.registerCurrentDeviceToken(appContext)
                    }
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    val alreadyGranted = ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.POST_NOTIFICATIONS
                    ) == PackageManager.PERMISSION_GRANTED
                    if (!alreadyGranted) {
                        val prefs = appContext.getSharedPreferences("kalpe_notif_prompt", android.content.Context.MODE_PRIVATE)
                        if (!prefs.getBoolean("asked_once", false)) {
                            prefs.edit().putBoolean("asked_once", true).apply()
                            runCatching {
                                notificationPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            }
                        }
                    }
                }
            }

            key(vmKey) {
                val sharedWorkspaceSession = remember(vmKey) { WorkspaceSession(appContext, uid) }
                val viewModel: ErpViewModel = viewModel(
                    key = vmKey,
                    factory = viewModelFactory {
                        initializer {
                            ErpViewModel(
                                appContext = appContext,
                                workspaceSession = sharedWorkspaceSession,
                                teamWorkspaceRepository = TeamWorkspaceRepository(appContext),
                                erpRepository = ErpRepository(appContext, sharedWorkspaceSession),
                                eppMachineryRepository = EppMachineryRepository(appContext, sharedWorkspaceSession),
                                financeAuditRepository = FinanceAuditRepository(appContext, sharedWorkspaceSession),
                                departmentRepository = DepartmentRepository(appContext, sharedWorkspaceSession),
                                v3OperationsRepository = V3OperationsRepository(appContext, sharedWorkspaceSession)
                            )
                        }
                    }
                )
                val industrialViewModel: IndustrialViewModel = viewModel(
                    key = "industrial_$vmKey",
                    factory = viewModelFactory {
                        initializer {
                            IndustrialViewModel(
                                appContext = appContext,
                                workspaceSession = sharedWorkspaceSession
                            )
                        }
                    }
                )
                val distributionViewModel: DistributionViewModel = viewModel(
                    key = "distribution_$vmKey",
                    factory = viewModelFactory {
                        initializer {
                            DistributionViewModel(
                                appContext = appContext,
                                workspaceSession = sharedWorkspaceSession
                            )
                        }
                    }
                )
                val marketViewModel: MarketViewModel = viewModel(
                    key = "market_$vmKey",
                    factory = viewModelFactory {
                        initializer {
                            MarketViewModel(appContext = appContext)
                        }
                    }
                )
                val posViewModel: PosViewModel = viewModel(
                    key = "pos_$vmKey",
                    factory = viewModelFactory {
                        initializer {
                            PosViewModel(
                                appContext = appContext,
                                workspaceSession = sharedWorkspaceSession
                            )
                        }
                    }
                )
                ErpAppShell(
                    viewModel = viewModel,
                    marketViewModel = marketViewModel,
                    industrialViewModel = industrialViewModel,
                    distributionViewModel = distributionViewModel,
                    posViewModel = posViewModel,
                    onRequestSignOut = {
                        // 1. Unmount authenticated UI and cancel all Firestore listeners BEFORE revoking token.
                        authState = RootAuthState.SigningOut
                        scope.launch {
                            withContext(Dispatchers.IO) {
                                FcmTokenManager.deactivateCurrentDeviceToken(appContext)
                            }
                            posViewModel.prepareForSignOut()
                            distributionViewModel.prepareForSignOut()
                            industrialViewModel.prepareForSignOut()
                            marketViewModel.prepareForSignOut()
                            viewModel.prepareForSignOut()
                            delay(80L)
                            onClearActivityViewModels()
                            delay(60L)
                            signOut(
                                credentialManager = credentialManagerProvider.value,
                                scope = scope,
                                onSignOutComplete = {
                                    sessionNonce += 1
                                    authState = RootAuthState.SignedOut
                                }
                            )
                        }
                    }
                )
            }
        }
    }
}
