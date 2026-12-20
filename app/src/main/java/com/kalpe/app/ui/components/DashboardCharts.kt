package com.kalpe.app.ui.components

import com.kalpe.app.ui.theme.kalpeColors
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kalpe.app.data.model.InvoiceStatus
import com.kalpe.app.data.model.MachineryStatus
import com.kalpe.app.data.model.MaintenanceStatus
import com.kalpe.app.ui.theme.AmberTertiary
import com.kalpe.app.ui.theme.CrimsonDanger
import com.kalpe.app.ui.theme.EmeraldSuccess
import com.kalpe.app.ui.theme.CyanSecondary
import com.kalpe.app.viewmodel.ErpWorkspaceSnapshot

private val ChartPalette = listOf(
    Color(0xFF0B5AA8),
    Color(0xFF00897B),
    Color(0xFFE67E22),
    Color(0xFF7B1FA2),
    Color(0xFFD32F2F),
    Color(0xFF3949AB)
)

/**
 * Interactive executive BI charts for the Dashboard:
 * 0 = Valor de Inventario por Rubro (interactive horizontal bars)
 * 1 = Cuentas por Pagar (CxP) & Retenciones SENIAT (interactive donut)
 * 2 = Flota de Maquinarias & Cumplimiento Preventivo (dual radial gauges)
 */
@Composable
fun DashboardChartsSection(
    snapshot: ErpWorkspaceSnapshot,
    modifier: Modifier = Modifier
) {
    var selectedChart by remember { mutableIntStateOf(0) }

    ElevatedCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("dashboard_charts_card"),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.elevatedCardColors(
            containerColor = MaterialTheme.colorScheme.surface
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column {
                Text(
                    text = "Inteligencia Gerencial Visual",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Toca una barra o segmento para inspeccionar montos en USD y Bs. (BCV ${"%.2f".format(snapshot.settings.bcvRate)})",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = selectedChart == 0,
                    onClick = { selectedChart = 0 },
                    label = { Text("Inventario") },
                    modifier = Modifier.testTag("chart_tab_inventory")
                )
                FilterChip(
                    selected = selectedChart == 1,
                    onClick = { selectedChart = 1 },
                    label = { Text("Cuentas por Pagar") },
                    modifier = Modifier.testTag("chart_tab_cxp")
                )
                FilterChip(
                    selected = selectedChart == 2,
                    onClick = { selectedChart = 2 },
                    label = { Text("Flota y Mantenimiento") },
                    modifier = Modifier.testTag("chart_tab_fleet")
                )
            }

            when (selectedChart) {
                0 -> InventoryCategoryBarChart(snapshot)
                1 -> PayablesDonutChart(snapshot)
                else -> FleetMaintenanceGauges(snapshot)
            }
        }
    }
}

@Composable
private fun InventoryCategoryBarChart(snapshot: ErpWorkspaceSnapshot) {
    val grouped = remember(snapshot.products) {
        snapshot.products
            .groupBy { it.category.ifBlank { "General" } }
            .map { (category, list) ->
                Triple(category, list.sumOf { it.totalValueUsd() }, list.size)
            }
            .sortedByDescending { it.second }
            .take(6)
    }

    if (grouped.isEmpty()) {
        Text(
            text = "Sin productos en esta empresa para graficar.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        return
    }

    var selectedCategory by remember(grouped) { mutableStateOf(grouped.first().first) }
    val maxVal = grouped.maxOf { it.second }.coerceAtLeast(1.0)
    val totalVal = grouped.sumOf { it.second }.coerceAtLeast(1.0)

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        grouped.forEachIndexed { idx, (category, valueUsd, skuCount) ->
            val fraction by animateFloatAsState(
                targetValue = (valueUsd / maxVal).toFloat().coerceIn(0.04f, 1f),
                animationSpec = tween(durationMillis = 550),
                label = "bar_$idx"
            )
            val color = ChartPalette[idx % ChartPalette.size]
            val isSelected = selectedCategory == category

            Surface(
                shape = RoundedCornerShape(10.dp),
                color = if (isSelected) color.copy(alpha = 0.10f) else Color.Transparent,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .clickable { selectedCategory = category }
                    .padding(horizontal = 6.dp, vertical = 5.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "$category ($skuCount)",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = "${formatUsd(valueUsd)} (${"%.0f".format((valueUsd / totalVal) * 100)}%)",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = color
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(10.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(fraction)
                                .height(10.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(color)
                        )
                    }
                }
            }
        }

        val activeRow = grouped.firstOrNull { it.first == selectedCategory }
        if (activeRow != null) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "Rubro ${activeRow.first}: ${formatUsd(activeRow.second)} • ${formatBs(activeRow.second, snapshot.settings.bcvRate)} (${activeRow.third} SKUs)",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                )
            }
        }
    }
}

@Composable
private fun PayablesDonutChart(snapshot: ErpWorkspaceSnapshot) {
    val activeInvoices = snapshot.vendorInvoices.filter { it.status != InvoiceStatus.ANULADA.code }
    val paid = activeInvoices.sumOf { it.paidUsd }
    val pending = activeInvoices
        .filter { it.status != InvoiceStatus.PAGADA.code }
        .sumOf { it.remainingUsd() }
    val seniat = activeInvoices.sumOf { it.withholdingUsd }
    val total = (paid + pending + seniat).coerceAtLeast(0.01)
    val trackColor = MaterialTheme.colorScheme.outlineVariant

    val segments = listOf(
        Triple("Pagado", paid, EmeraldSuccess),
        Triple("Saldo Pendiente", pending, AmberTertiary),
        Triple("IVA Retenido", seniat, CyanSecondary)
    )

    var selectedIdx by remember { mutableIntStateOf(1) }

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Box(
            modifier = Modifier.size(132.dp),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.size(124.dp)) {
                val stroke = 22.dp.toPx()
                val arcSize = Size(size.width - stroke, size.height - stroke)
                val topLeft = Offset(stroke / 2f, stroke / 2f)

                if (paid + pending + seniat <= 0.001) {
                    drawArc(
                        color = trackColor,
                        startAngle = 0f,
                        sweepAngle = 360f,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = stroke)
                    )
                } else {
                    var startAngle = -90f
                    segments.forEachIndexed { idx, (_, amount, color) ->
                        val sweep = ((amount / total) * 360.0).toFloat()
                        if (sweep > 0.5f) {
                            drawArc(
                                color = color,
                                startAngle = startAngle,
                                sweepAngle = (sweep - 2f).coerceAtLeast(1f),
                                useCenter = false,
                                topLeft = topLeft,
                                size = arcSize,
                                style = Stroke(
                                    width = if (idx == selectedIdx) stroke + 4f else stroke,
                                    cap = StrokeCap.Butt
                                )
                            )
                            startAngle += sweep
                        }
                    }
                }
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = segments[selectedIdx].first,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = formatUsd(segments[selectedIdx].second),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.ExtraBold,
                    color = segments[selectedIdx].third
                )
            }
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            segments.forEachIndexed { idx, (label, amount, color) ->
                val pct = if (paid + pending + seniat <= 0.001) 0.0 else (amount / total) * 100.0
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (selectedIdx == idx) color.copy(alpha = 0.12f) else Color.Transparent,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { selectedIdx = idx }
                        .padding(horizontal = 8.dp, vertical = 6.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(10.dp)
                                    .clip(CircleShape)
                                    .background(color)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (selectedIdx == idx) FontWeight.Bold else FontWeight.Medium
                            )
                        }
                        Text(
                            text = "${formatUsd(amount)} (${"%.0f".format(pct)}%)",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
            Text(
                text = "Ref. Bs.: ${formatBs(segments[selectedIdx].second, snapshot.settings.bcvRate)}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun FleetMaintenanceGauges(snapshot: ErpWorkspaceSnapshot) {
    val totalAssets = snapshot.machineryAssets.size
    val operativeAssets = snapshot.machineryAssets.count { it.status == MachineryStatus.OPERATIVA.code }
    val fleetPct = if (totalAssets == 0) 1f else operativeAssets.toFloat() / totalAssets.toFloat()

    val totalTasks = snapshot.maintenanceTasks.size
    val doneTasks = snapshot.maintenanceTasks.count { it.status == MaintenanceStatus.EJECUTADA.code }
    val maintPct = if (totalTasks == 0) 1f else doneTasks.toFloat() / totalTasks.toFloat()

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceEvenly
    ) {
        RadialGaugeItem(
            title = "Flota Operativa",
            valueLabel = "$operativeAssets / $totalAssets",
            fraction = fleetPct,
            color = if (fleetPct >= 0.75f) EmeraldSuccess else if (fleetPct >= 0.45f) AmberTertiary else CrimsonDanger
        )
        RadialGaugeItem(
            title = "Mantto. Ejecutado",
            valueLabel = "$doneTasks / $totalTasks",
            fraction = maintPct,
            color = if (maintPct >= 0.7f) kalpeColors.slate else kalpeColors.warning
        )
    }
}

@Composable
private fun RadialGaugeItem(
    title: String,
    valueLabel: String,
    fraction: Float,
    color: Color
) {
    val animated by animateFloatAsState(
        targetValue = fraction.coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 600),
        label = "gauge_$title"
    )
    val trackColor = MaterialTheme.colorScheme.outlineVariant
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            modifier = Modifier.size(106.dp),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.size(96.dp)) {
                val stroke = 12.dp.toPx()
                val arcSize = Size(size.width - stroke, size.height - stroke)
                val topLeft = Offset(stroke / 2f, stroke / 2f)
                drawArc(
                    color = trackColor,
                    startAngle = 140f,
                    sweepAngle = 260f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = stroke, cap = StrokeCap.Round)
                )
                drawArc(
                    color = color,
                    startAngle = 140f,
                    sweepAngle = 260f * animated,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = stroke, cap = StrokeCap.Round)
                )
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = "${(animated * 100).toInt()}%",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.ExtraBold,
                    color = color
                )
                Text(
                    text = valueLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Text(
            text = title,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold
        )
    }
}
