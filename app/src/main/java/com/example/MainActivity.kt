package com.example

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
import com.example.data.firebase.FirestoreProvider
import com.example.data.firebase.OperatorAccessManager
import com.example.data.firebase.configureAppCheck
import com.example.data.firebase.signOut
import com.example.data.repository.DepartmentRepository
import com.example.data.repository.EppMachineryRepository
import com.example.data.repository.ErpRepository
import com.example.data.repository.FinanceAuditRepository
import com.example.data.repository.TeamWorkspaceRepository
import com.example.data.repository.V3OperationsRepository
import com.example.data.repository.WorkspaceSession
import com.example.ui.ErpAppShell
import com.example.ui.screens.AuthScreen
import com.example.ui.theme.CyanSecondary
import com.example.ui.theme.NavyPrimaryDark
import com.example.ui.theme.NexusErpTheme
import com.example.viewmodel.ErpViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Keep onCreate minimal so the initial window SurfaceSyncGroup completes in < 16ms.
        // App Check is installed off the main thread immediately after the first frames render,
        // strictly before FirebaseAuth, Firestore, AI Logic, or any ViewModel is accessed.
        enableEdgeToEdge()

        val launchIntent = intent
        setContent {
            NexusErpTheme {
                NexusErpRoot(
                    launchIntent = launchIntent,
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
    data class SignedIn(val user: FirebaseUser, val sessionNonce: Int) : RootAuthState
}

@Composable
private fun NexusErpRoot(
    launchIntent: Intent?,
    onClearActivityViewModels: () -> Unit
) {
    val context = LocalContext.current
    val appContext = context.applicationContext
    val scope = rememberCoroutineScope()
    val credentialManagerProvider = remember(context) { lazy { CredentialManager.create(context) } }

    var sessionNonce by remember { mutableStateOf(1) }
    var authState by remember { mutableStateOf<RootAuthState>(RootAuthState.Initializing) }
    var firebaseAuth by remember { mutableStateOf<FirebaseAuth?>(null) }

    // Allow the initial window frames and edge-to-edge insets SurfaceSyncGroup to commit
    // cleanly before initializing Firebase App Check, Auth SharedPreferences, or ViewModels.
    LaunchedEffect(Unit) {
        withFrameNanos { }
        withFrameNanos { }
        delay(120L)
        val resolvedAuth = withContext(Dispatchers.IO) {
            configureAppCheck(appContext, launchIntent)
            val auth = Firebase.auth
            // Warm the named Firestore instance and operator prefs on IO thread so UI never blocks main thread.
            FirestoreProvider.get(appContext)
            OperatorAccessManager.preloadLocalProfiles(appContext)
            auth
        }
        firebaseAuth = resolvedAuth
        val user = resolvedAuth.currentUser
        authState = if (user != null) {
            RootAuthState.SignedIn(user, sessionNonce)
        } else {
            RootAuthState.SignedOut
        }
    }

    DisposableEffect(firebaseAuth) {
        val auth = firebaseAuth ?: return@DisposableEffect onDispose {}
        val listener = FirebaseAuth.AuthStateListener { updated ->
            if (authState is RootAuthState.SigningOut) return@AuthStateListener
            val user = updated.currentUser
            val current = authState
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
                if (state is RootAuthState.SigningOut) {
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
                            text = "Cerrando sesión de forma segura...",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White
                        )
                    }
                }
            }
        }

        RootAuthState.SignedOut -> {
            AuthScreen(
                onAuthSuccess = {
                    val user = (firebaseAuth ?: Firebase.auth).currentUser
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
            key(vmKey) {
                val viewModel: ErpViewModel = viewModel(
                    key = vmKey,
                    factory = viewModelFactory {
                        initializer {
                            val workspaceSession = WorkspaceSession(appContext, uid)
                            ErpViewModel(
                                appContext = appContext,
                                workspaceSession = workspaceSession,
                                teamWorkspaceRepository = TeamWorkspaceRepository(appContext),
                                erpRepository = ErpRepository(appContext, workspaceSession),
                                eppMachineryRepository = EppMachineryRepository(appContext, workspaceSession),
                                financeAuditRepository = FinanceAuditRepository(appContext, workspaceSession),
                                departmentRepository = DepartmentRepository(appContext, workspaceSession),
                                v3OperationsRepository = V3OperationsRepository(appContext, workspaceSession)
                            )
                        }
                    }
                )
                ErpAppShell(
                    viewModel = viewModel,
                    onRequestSignOut = {
                        // 1. Unmount authenticated UI and cancel all Firestore listeners BEFORE revoking token.
                        authState = RootAuthState.SigningOut
                        scope.launch {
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
