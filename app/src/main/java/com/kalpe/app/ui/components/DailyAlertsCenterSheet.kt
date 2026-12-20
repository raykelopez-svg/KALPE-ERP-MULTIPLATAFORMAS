package com.kalpe.app.ui.components

import com.kalpe.app.ui.theme.kalpeColors
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kalpe.app.ui.theme.AmberContainer
import com.kalpe.app.ui.theme.AmberTertiary
import com.kalpe.app.ui.theme.CrimsonContainer
import com.kalpe.app.ui.theme.CrimsonDanger
import com.kalpe.app.ui.theme.CyanContainer
import com.kalpe.app.ui.theme.CyanSecondary
import com.kalpe.app.ui.theme.EmeraldContainer
import com.kalpe.app.ui.theme.EmeraldSuccess
import com.kalpe.app.viewmodel.ErpAlertCategory
import com.kalpe.app.viewmodel.ErpAlertItem
import com.kalpe.app.viewmodel.ErpAlertSeverity

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DailyAlertsCenterSheet(
    alerts: List<ErpAlertItem>,
    companyName: String,
    onSelectAlert: (ErpAlertItem) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var selectedCategory by remember { mutableStateOf(ErpAlertCategory.TODAS) }

    val filteredAlerts = remember(alerts, selectedCategory) {
        when (selectedCategory) {
            ErpAlertCategory.TODAS -> alerts
            ErpAlertCategory.CRITICAS -> alerts.filter { it.severity == ErpAlertSeverity.CRITICA }
            else -> alerts.filter { it.category == selectedCategory }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        modifier = Modifier.testTag("daily_alerts_center_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Icon(
                        imageVector = Icons.Rounded.NotificationsActive,
                        contentDescription = null,
                        tint = if (alerts.any { it.severity == ErpAlertSeverity.CRITICA }) kalpeColors.danger else kalpeColors.slate,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text(
                            text = "Centro de Alertas y Pendientes",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "$companyName • ${alerts.size} elemento(s) por atender hoy",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                TextButton(onClick = onDismiss) { Text("Cerrar") }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                ErpAlertCategory.entries.forEach { cat ->
                    val count = when (cat) {
                        ErpAlertCategory.TODAS -> alerts.size
                        ErpAlertCategory.CRITICAS -> alerts.count { it.severity == ErpAlertSeverity.CRITICA }
                        else -> alerts.count { it.category == cat }
                    }
                    FilterChip(
                        selected = selectedCategory == cat,
                        onClick = { selectedCategory = cat },
                        label = { Text("${cat.label} ($count)") },
                        modifier = Modifier.testTag("alerts_filter_${cat.name.lowercase()}")
                    )
                }
            }

            if (filteredAlerts.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = kalpeColors.successContainer.copy(alpha = 0.5f),
                    border = BorderStroke(1.dp, EmeraldSuccess.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth().padding(bottom = 24.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = kalpeColors.success, modifier = Modifier.size(28.dp))
                        Column {
                            Text("Todo al día en esta categoría", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            Text(
                                "No hay alertas ni pendientes abiertos en ${companyName}.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(420.dp),
                    contentPadding = PaddingValues(bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(filteredAlerts, key = { it.id }) { alert ->
                        AlertRowCard(
                            alert = alert,
                            onResolveClick = { onSelectAlert(alert) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AlertRowCard(
    alert: ErpAlertItem,
    onResolveClick: () -> Unit
) {
    val (accent, container, icon) = when (alert.severity) {
        ErpAlertSeverity.CRITICA -> Triple(CrimsonDanger, CrimsonContainer, Icons.Rounded.ErrorOutline)
        ErpAlertSeverity.ALTA -> Triple(AmberTertiary, AmberContainer, Icons.Rounded.WarningAmber)
        ErpAlertSeverity.INFO -> Triple(CyanSecondary, CyanContainer, Icons.Rounded.Schedule)
    }

    Surface(
        onClick = onResolveClick,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
        tonalElevation = 1.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("alert_card_${alert.id}")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.Top
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = container.copy(alpha = 0.7f)
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = alert.severity.label,
                        tint = accent,
                        modifier = Modifier.padding(8.dp).size(20.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        StatusPill(
                            label = alert.severity.label.uppercase(),
                            containerColor = container,
                            contentColor = accent
                        )
                        Text(
                            text = alert.companyName,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text(
                        text = alert.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = alert.detail,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                FilledTonalButton(onClick = onResolveClick) {
                    Text(alert.actionLabel, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.width(6.dp))
                    Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = null, modifier = Modifier.size(16.dp))
                }
            }
        }
    }
}

/**
 * Compact Dashboard summary strip surfacing the top urgent alerts of the day with 1-tap resolution.
 */
@Composable
fun DashboardDailyAlertsBanner(
    alerts: List<ErpAlertItem>,
    onOpenAllAlerts: () -> Unit,
    onSelectAlert: (ErpAlertItem) -> Unit
) {
    val criticalCount = alerts.count { it.severity == ErpAlertSeverity.CRITICA }
    val borderColor: Color = when {
        criticalCount > 0 -> CrimsonDanger.copy(alpha = 0.55f)
        alerts.isNotEmpty() -> AmberTertiary.copy(alpha = 0.55f)
        else -> EmeraldSuccess.copy(alpha = 0.45f)
    }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.2.dp, borderColor),
        tonalElevation = 2.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("dashboard_daily_alerts_banner")
    ) {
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
                    Icon(
                        imageVector = if (alerts.isEmpty()) Icons.Rounded.CheckCircle else Icons.Rounded.NotificationsActive,
                        contentDescription = null,
                        tint = when {
                            criticalCount > 0 -> CrimsonDanger
                            alerts.isNotEmpty() -> AmberTertiary
                            else -> EmeraldSuccess
                        },
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (alerts.isEmpty()) "Operación al día hoy" else "Pendientes Operativos de Hoy (${alerts.size})",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                }
                TextButton(
                    onClick = onOpenAllAlerts,
                    modifier = Modifier.testTag("dashboard_open_all_alerts_button")
                ) {
                    Text(if (alerts.isEmpty()) "Ver centro" else "Ver todas")
                }
            }

            if (alerts.isEmpty()) {
                Text(
                    text = "Sin quiebres de stock, OC vencidas ni novedades críticas pendientes en la empresa activa.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                alerts.take(3).forEach { alert ->
                    val pillBg = when (alert.severity) {
                        ErpAlertSeverity.CRITICA -> CrimsonContainer
                        ErpAlertSeverity.ALTA -> AmberContainer
                        ErpAlertSeverity.INFO -> CyanContainer
                    }
                    val pillFg = when (alert.severity) {
                        ErpAlertSeverity.CRITICA -> CrimsonDanger
                        ErpAlertSeverity.ALTA -> AmberTertiary
                        ErpAlertSeverity.INFO -> CyanSecondary
                    }
                    Surface(
                        onClick = { onSelectAlert(alert) },
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            StatusPill(
                                label = alert.severity.label,
                                containerColor = pillBg,
                                contentColor = pillFg
                            )
                            Text(
                                text = alert.title,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = alert.actionLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = kalpeColors.slate,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
    }
}
