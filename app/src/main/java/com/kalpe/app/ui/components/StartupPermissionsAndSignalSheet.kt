package com.kalpe.app.ui.components

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.LocationManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.CurrencyExchange
import androidx.compose.material.icons.rounded.GpsFixed
import androidx.compose.material.icons.rounded.GpsOff
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SignalCellularAlt
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.kalpe.app.viewmodel.NetworkSyncStatus
import com.kalpe.app.viewmodel.NetworkTransportProfile
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val KALPE_DEVICE_PREFS = "kalpe_device_prefs_v1"
private const val KEY_PERMS_PROMPTED = "startup_perms_prompted_v1"
private const val KEY_MANUAL_SIGNAL_SAVER = "manual_signal_saver_v1"

object KalpeDevicePreferences {
    fun wasStartupPermissionsPrompted(context: Context): Boolean =
        context.getSharedPreferences(KALPE_DEVICE_PREFS, Context.MODE_PRIVATE)
            .getBoolean(KEY_PERMS_PROMPTED, false)

    fun markStartupPermissionsPrompted(context: Context) {
        context.getSharedPreferences(KALPE_DEVICE_PREFS, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_PERMS_PROMPTED, true)
            .apply()
    }

    fun isManualSignalSaverEnabled(context: Context): Boolean =
        context.getSharedPreferences(KALPE_DEVICE_PREFS, Context.MODE_PRIVATE)
            .getBoolean(KEY_MANUAL_SIGNAL_SAVER, false)

    fun setManualSignalSaverEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(KALPE_DEVICE_PREFS, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_MANUAL_SIGNAL_SAVER, enabled)
            .apply()
    }

    fun requiredRuntimePermissions(): List<String> = buildList {
        add(Manifest.permission.CAMERA)
        add(Manifest.permission.ACCESS_FINE_LOCATION)
        add(Manifest.permission.ACCESS_COARSE_LOCATION)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            add(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    fun missingRuntimePermissions(context: Context): List<String> =
        requiredRuntimePermissions().filter { perm ->
            ContextCompat.checkSelfPermission(context, perm) != PackageManager.PERMISSION_GRANTED
        }

    fun isPermissionGranted(context: Context, perm: String): Boolean =
        ContextCompat.checkSelfPermission(context, perm) == PackageManager.PERMISSION_GRANTED

    fun isGpsProviderEnabled(context: Context): Boolean = runCatching {
        val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return false
        lm.isProviderEnabled(LocationManager.GPS_PROVIDER) ||
            lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER)
    }.getOrDefault(false)
}

@Composable
fun StartupPermissionsAndSignalDialog(
    isFirstLaunchPrompt: Boolean,
    networkStatus: NetworkSyncStatus,
    transportProfile: NetworkTransportProfile,
    manualSignalSaver: Boolean,
    bcvLastSyncDate: String,
    bcvRate: Double,
    onToggleManualSignalSaver: (Boolean) -> Unit,
    onSyncBcvNow: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var refreshTick by remember { mutableIntStateOf(0) }

    val cameraGranted = remember(refreshTick) {
        KalpeDevicePreferences.isPermissionGranted(context, Manifest.permission.CAMERA)
    }
    val locationGranted = remember(refreshTick) {
        KalpeDevicePreferences.isPermissionGranted(context, Manifest.permission.ACCESS_FINE_LOCATION) ||
            KalpeDevicePreferences.isPermissionGranted(context, Manifest.permission.ACCESS_COARSE_LOCATION)
    }
    val notificationsGranted = remember(refreshTick) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            KalpeDevicePreferences.isPermissionGranted(context, Manifest.permission.POST_NOTIFICATIONS)
        } else {
            true
        }
    }
    val gpsEnabled = remember(refreshTick) { KalpeDevicePreferences.isGpsProviderEnabled(context) }
    val missingPerms = remember(refreshTick) { KalpeDevicePreferences.missingRuntimePermissions(context) }
    val todayIso = remember {
        SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
    }
    val isBcvOutdated = bcvLastSyncDate.isNotBlank() && bcvLastSyncDate != todayIso

    val permissionsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        refreshTick += 1
        KalpeDevicePreferences.markStartupPermissionsPrompted(context)
    }

    AlertDialog(
        onDismissRequest = {
            KalpeDevicePreferences.markStartupPermissionsPrompted(context)
            onDismiss()
        },
        title = {
            Text(
                text = if (isFirstLaunchPrompt) {
                    "Permisos y Ahorro de Señal"
                } else {
                    "Permisos, Señal y Estado del Equipo"
                },
                fontWeight = FontWeight.ExtraBold
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Otorga los permisos esenciales para que Kálpe funcione al 100% (escáner QR, rutas GPS y alertas en tiempo real). Puedes continuar aunque omitas alguno.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                PermissionStatusRow(
                    icon = Icons.Rounded.CameraAlt,
                    title = "Cámara",
                    subtitle = "Escáner QR de productos, maquinarias y notas.",
                    granted = cameraGranted
                )
                PermissionStatusRow(
                    icon = Icons.Rounded.GpsFixed,
                    title = "Ubicación GPS",
                    subtitle = "Rutas de transporte, paradas Google Maps y campo.",
                    granted = locationGranted
                )
                PermissionStatusRow(
                    icon = Icons.Rounded.NotificationsActive,
                    title = "Notificaciones",
                    subtitle = "Alertas de OC, stock crítico y vencimientos LOPCYMAT.",
                    granted = notificationsGranted
                )

                if (missingPerms.isNotEmpty()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                permissionsLauncher.launch(missingPerms.toTypedArray())
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("grant_startup_permissions_button")
                        ) {
                            Text("Otorgar permisos")
                        }
                        OutlinedButton(
                            onClick = {
                                val intent = Intent(
                                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                    Uri.fromParts("package", context.packageName, null)
                                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                runCatching { context.startActivity(intent) }
                            },
                            modifier = Modifier.testTag("open_android_app_settings_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Settings,
                                contentDescription = "Ajustes de Android",
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }

                HorizontalDivider()

                // Signal saver & offline mode
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (manualSignalSaver || networkStatus == NetworkSyncStatus.OFFLINE) {
                        MaterialTheme.colorScheme.tertiaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.CloudOff,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "Modo Ahorro de Señal (Sin Red)",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = "Pausa reintentos en segundo plano para ahorrar señal, datos y batería. Todo se guarda localmente y sube al reconectar.",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        Switch(
                            checked = manualSignalSaver,
                            onCheckedChange = onToggleManualSignalSaver,
                            modifier = Modifier.testTag("toggle_signal_saver_switch")
                        )
                    }
                }

                // Device & ERP quick signals
                Text(
                    text = "Estado actual y avisos útiles",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold
                )

                val netIcon = when (transportProfile) {
                    NetworkTransportProfile.WIFI -> Icons.Rounded.Wifi
                    NetworkTransportProfile.MOBILE_DATA -> Icons.Rounded.SignalCellularAlt
                    NetworkTransportProfile.OFFLINE -> Icons.Rounded.CloudOff
                }
                StatusSignalChipRow(
                    icon = netIcon,
                    title = "Red: ${transportProfile.label}",
                    detail = when {
                        networkStatus == NetworkSyncStatus.OFFLINE ->
                            "Ahorro automático activo: los reintentos de red están pausados."
                        manualSignalSaver ->
                            "Sincronización pausada manualmente para ahorrar datos/señal."
                        transportProfile == NetworkTransportProfile.MOBILE_DATA ->
                            "Usando datos móviles. Activa Ahorro de Señal si estás en zona de poca cobertura."
                        else -> "Conectado y sincronizando en tiempo real."
                    },
                    isWarning = networkStatus == NetworkSyncStatus.OFFLINE || manualSignalSaver
                )

                StatusSignalChipRow(
                    icon = if (gpsEnabled) Icons.Rounded.GpsFixed else Icons.Rounded.GpsOff,
                    title = if (gpsEnabled) "Sensor GPS activo" else "GPS del teléfono apagado",
                    detail = if (gpsEnabled) {
                        "Listo para marcar paradas y ubicación real."
                    } else {
                        "Enciende la Ubicación en tu teléfono para usar rutas y mapa en vivo."
                    },
                    isWarning = !gpsEnabled
                )

                StatusSignalChipRow(
                    icon = Icons.Rounded.CurrencyExchange,
                    title = "Tasa BCV: Bs. ${String.format(Locale.US, "%.2f", bcvRate)}",
                    detail = if (isBcvOutdated) {
                        "Última actualización: $bcvLastSyncDate (no corresponde a hoy)."
                    } else {
                        "Actualizada al día (${bcvLastSyncDate.ifBlank { todayIso }})."
                    },
                    isWarning = isBcvOutdated,
                    actionLabel = if (isBcvOutdated && networkStatus == NetworkSyncStatus.ONLINE && !manualSignalSaver) {
                        "Actualizar BCV"
                    } else null,
                    onAction = onSyncBcvNow
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    KalpeDevicePreferences.markStartupPermissionsPrompted(context)
                    onDismiss()
                },
                modifier = Modifier.testTag("close_permissions_signal_dialog")
            ) {
                Text(if (missingPerms.isEmpty()) "Listo" else "Continuar")
            }
        }
    )
}

@Composable
private fun PermissionStatusRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    granted: Boolean
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (granted) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Icon(
                imageVector = if (granted) Icons.Rounded.CheckCircle else Icons.Rounded.WarningAmber,
                contentDescription = if (granted) "Concedido" else "Pendiente",
                tint = if (granted) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.tertiary,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
private fun StatusSignalChipRow(
    icon: ImageVector,
    title: String,
    detail: String,
    isWarning: Boolean,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = if (isWarning) {
            MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.7f)
        } else {
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
        },
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (isWarning) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.size(18.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                    Text(
                        detail,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            if (actionLabel != null && onAction != null) {
                TextButton(
                    onClick = onAction,
                    modifier = Modifier.align(Alignment.End)
                ) {
                    Text(actionLabel)
                }
            }
        }
    }
}
