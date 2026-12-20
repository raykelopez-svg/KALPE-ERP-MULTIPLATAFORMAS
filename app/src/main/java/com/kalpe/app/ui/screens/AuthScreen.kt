package com.kalpe.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Business
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.Login
import androidx.compose.material.icons.rounded.PrecisionManufacturing
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.credentials.CredentialManager
import com.kalpe.app.R
import com.kalpe.app.data.firebase.OperatorAccessManager
import com.kalpe.app.data.firebase.attemptAutoSignIn
import com.kalpe.app.data.firebase.onGoogleSignInClicked
import com.kalpe.app.ui.components.AsyncDrawableImage
import com.kalpe.app.ui.theme.CyanSecondary
import com.kalpe.app.ui.theme.EmeraldSuccess
import com.kalpe.app.ui.theme.NavyPrimary
import com.kalpe.app.ui.theme.NavyPrimaryDark
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun AuthScreen(
    onAuthSuccess: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManagerProvider = remember(context) { lazy { CredentialManager.create(context) } }

    var isLoading by remember { mutableStateOf(false) }
    var isCheckingSession by remember { mutableStateOf(true) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var autoSignInJob by remember { mutableStateOf<Job?>(null) }

    // Hard watchdog + non-blocking silent session check so UI is never frozen even if
    // the emulator window loses focus or Play Services is unresponsive.
    LaunchedEffect(Unit) {
        delay(250L)
        if (!isLoading) {
            autoSignInJob = attemptAutoSignIn(
                context = context,
                credentialManager = credentialManagerProvider.value,
                onAuthSuccess = {
                    isCheckingSession = false
                    onAuthSuccess()
                },
                onUnauthenticated = {
                    isCheckingSession = false
                },
                scope = scope
            )
        }
        delay(2_800L)
        isCheckingSession = false
    }

    fun finishWithGoogleAuth() {
        scope.launch {
            isLoading = false
            onAuthSuccess()
        }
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
                        resId = R.drawable.ic_kalpe_logo,
                        contentDescription = "Logotipo de Kálpe",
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
                    text = "Kálpe",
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

                Spacer(Modifier.height(20.dp))

                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = Color.White.copy(alpha = 0.08f),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = "Inicia sesión directamente con tu cuenta Google como propietario o para acceder a tus grupos de trabajo empresariales.",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFFCBD5E1),
                            textAlign = TextAlign.Center
                        )

                        errorMessage?.let { msg ->
                            Surface(
                                color = Color(0xFF7F1D1D),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = msg,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color(0xFFFECACA),
                                    modifier = Modifier.padding(12.dp)
                                )
                            }
                        }

                        Button(
                            onClick = {
                                autoSignInJob?.cancel()
                                autoSignInJob = null
                                isCheckingSession = false
                                errorMessage = null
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
                            enabled = !isLoading,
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
                            if (isLoading) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(22.dp),
                                    strokeWidth = 2.5.dp,
                                    color = NavyPrimary
                                )
                                Spacer(Modifier.width(12.dp))
                                Text(
                                    text = "Conectando...",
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

                        if (isCheckingSession && !isLoading) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(14.dp),
                                    strokeWidth = 2.dp,
                                    color = Color(0xFF7DD3FC)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = "Buscando sesión guardada...",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color(0xFFCBD5E1)
                                )
                            }
                        }
                    }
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
                            subtitle = "Empresas ilimitadas, tasa BCV, Cuentas por Pagar y retenciones IVA.",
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
