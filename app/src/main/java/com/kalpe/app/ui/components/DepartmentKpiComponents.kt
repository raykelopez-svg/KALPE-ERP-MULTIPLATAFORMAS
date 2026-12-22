package com.kalpe.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Assessment
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.TrendingDown
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kalpe.app.data.model.PdfTextOverrides
import com.kalpe.app.data.pdf.DepartmentPdfGenerator
import com.kalpe.app.data.util.DepartmentKpiEngine
import com.kalpe.app.data.util.DepartmentKpiId
import com.kalpe.app.data.util.KpiTone
import com.kalpe.app.ui.theme.AmberContainer
import com.kalpe.app.ui.theme.AmberTertiary
import com.kalpe.app.ui.theme.CrimsonContainer
import com.kalpe.app.ui.theme.CrimsonDanger
import com.kalpe.app.ui.theme.EmeraldContainer
import com.kalpe.app.ui.theme.EmeraldSuccess
import com.kalpe.app.ui.theme.NavyContainer
import com.kalpe.app.ui.theme.NavyPrimary
import com.kalpe.app.viewmodel.ErpDestination
import com.kalpe.app.viewmodel.ErpWorkspaceSnapshot

@Composable
private fun kpiToneColors(tone: KpiTone): Pair<Color, Color> = when (tone) {
    KpiTone.EMERALD -> EmeraldSuccess to EmeraldContainer
    KpiTone.AMBER -> AmberTertiary to AmberContainer
    KpiTone.CRIMSON -> CrimsonDanger to CrimsonContainer
    KpiTone.PRIMARY -> NavyPrimary to NavyContainer
}

@Composable
fun ExecutiveDepartmentKpiBoard(
    snapshot: ErpWorkspaceSnapshot,
    onNavigate: (ErpDestination) -> Unit,
    onNotify: (String) -> Unit
) {
    val context = LocalContext.current
    var yearMonth by remember { mutableStateOf(DepartmentKpiEngine.currentYearMonth()) }
    var showLeaders by remember { mutableStateOf(true) }
    var showPdfPreview by remember { mutableStateOf(false) }

    val report = remember(snapshot, yearMonth) {
        DepartmentKpiEngine.compute(snapshot, yearMonth)
    }
    val (globalFg, globalBg) = kpiToneColors(report.globalTone)
    val (priceFg, priceBg) = kpiToneColors(report.purchasePriceSummary.tone)

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        tonalElevation = 1.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("executive_department_kpi_board")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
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
                    Icon(
                        imageVector = Icons.Rounded.Assessment,
                        contentDescription = "Indicadores de Gestión",
                        tint = NavyPrimary,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Column {
                        Text(
                            text = "Indicadores de Gestión por Departamento",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Comparativa vs ${DepartmentKpiEngine.formatMonthLabel(report.prevYearMonth)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                StatusPill(
                    label = "Global ${report.globalEfficiencyPct}%",
                    containerColor = globalBg,
                    contentColor = globalFg
                )
            }

            // Month switcher + PDF export
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = { yearMonth = DepartmentKpiEngine.shiftYearMonth(yearMonth, -1) },
                        modifier = Modifier.testTag("kpi_prev_month_btn")
                    ) {
                        Icon(Icons.Rounded.ChevronLeft, contentDescription = "Mes anterior")
                    }
                    Text(
                        text = DepartmentKpiEngine.formatMonthLabel(yearMonth),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                    IconButton(
                        onClick = { yearMonth = DepartmentKpiEngine.shiftYearMonth(yearMonth, 1) },
                        modifier = Modifier.testTag("kpi_next_month_btn")
                    ) {
                        Icon(Icons.Rounded.ChevronRight, contentDescription = "Mes siguiente")
                    }
                }
                OutlinedButton(
                    onClick = { showPdfPreview = true },
                    modifier = Modifier.testTag("kpi_export_pdf_btn")
                ) {
                    Icon(Icons.Rounded.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("PDF KPI")
                }
            }

            // Compras MoM Price Variance Highlight
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = priceBg.copy(alpha = 0.55f),
                border = BorderStroke(1.dp, priceFg.copy(alpha = 0.3f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = if ((report.purchasePriceSummary.variancePct ?: 0.0) <= 0.0) {
                            Icons.Rounded.TrendingDown
                        } else {
                            Icons.Rounded.TrendingUp
                        },
                        contentDescription = null,
                        tint = priceFg,
                        modifier = Modifier.size(18.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Compras (Precios Mes vs Mes Anterior)",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = priceFg
                        )
                        Text(
                            text = report.purchasePriceSummary.verdictLabel,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            // Department Efficiency Cards
            report.departments.forEach { dept ->
                val (fg, bg) = kpiToneColors(dept.tone)
                val (tFg, tBg) = kpiToneColors(dept.trendTone)
                Surface(
                    onClick = { onNavigate(dept.destination) },
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("kpi_dept_${dept.id.name.lowercase()}")
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = dept.title,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = dept.headline,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = "${dept.efficiencyPct}%",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = fg
                                )
                                if (dept.trendLabel.isNotBlank()) {
                                    StatusPill(
                                        label = dept.trendLabel,
                                        containerColor = tBg,
                                        contentColor = tFg
                                    )
                                }
                            }
                        }
                        LinearProgressIndicator(
                            progress = { dept.efficiencyPct / 100f },
                            color = fg,
                            trackColor = bg.copy(alpha = 0.4f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            dept.metrics.take(3).forEach { m ->
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = m.label,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = m.value,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Leaders Breakdown
            if (report.leaders.isNotEmpty()) {
                HorizontalDivider()
                Surface(
                    onClick = { showLeaders = !showLeaders },
                    color = Color.Transparent,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Cumplimiento por Líder de Operaciones (${report.leaders.size})",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Icon(
                            imageVector = if (showLeaders) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = if (showLeaders) "Ocultar líderes" else "Mostrar líderes"
                        )
                    }
                }
                if (showLeaders) {
                    report.leaders.forEach { l ->
                        val (lFg, lBg) = kpiToneColors(l.tone)
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.28f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = l.leaderName,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${l.assignedSites} sedes • Visitas ${l.visitsDone}/${l.visitsTotal} • Limp. ${l.cleaningDone}/${l.cleaningTotal} • Sup ${l.conformeCount}/${l.supervisionsCount}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Spacer(Modifier.width(8.dp))
                                StatusPill(
                                    label = "${l.efficiencyPct}%",
                                    containerColor = lBg,
                                    contentColor = lFg
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showPdfPreview) {
        val table = remember(report) { DepartmentKpiEngine.toPdfTable(report) }
        val periodLabel = DepartmentKpiEngine.formatMonthLabel(report.yearMonth)
        val docTitle = "INDICADORES DE GESTIÓN — $periodLabel (GLOBAL ${report.globalEfficiencyPct}%)"
        val cleanName = "Indicadores_Gestion_${snapshot.activeCompany?.shortName ?: "Kalpe"}_${report.yearMonth}".replace(" ", "_")
        PdfPreviewDialog(
            documentTitle = docTitle,
            fileName = "$cleanName.pdf",
            shareSubject = docTitle,
            initialOverrides = PdfTextOverrides(
                title = docTitle,
                subtitle = "${snapshot.activeCompany?.name ?: "Empresa"} • ${report.purchasePriceSummary.verdictLabel}",
                headerNote = snapshot.activeCompany?.pdfHeaderNote.orEmpty(),
                footerNote = snapshot.activeCompany?.pdfFooterNote.orEmpty()
            ),
            buildPdf = { ov ->
                DepartmentPdfGenerator.buildGenericTablePdf(
                    title = ov?.title?.ifBlank { docTitle } ?: docTitle,
                    subtitle = ov?.subtitle?.ifBlank { report.purchasePriceSummary.verdictLabel } ?: report.purchasePriceSummary.verdictLabel,
                    company = snapshot.activeCompany,
                    headers = table.first,
                    rows = table.second,
                    context = context,
                    overrides = ov
                )
            },
            onNotify = onNotify,
            onDismiss = { showPdfPreview = false }
        )
    }
}

@Composable
fun DepartmentEfficiencyBanner(
    snapshot: ErpWorkspaceSnapshot,
    departmentId: DepartmentKpiId,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }
    val report = remember(snapshot) { DepartmentKpiEngine.compute(snapshot) }
    val item = remember(report, departmentId) { report.departments.firstOrNull { it.id == departmentId } } ?: return
    val (fg, bg) = kpiToneColors(item.tone)
    val (tFg, tBg) = kpiToneColors(item.trendTone)

    Surface(
        onClick = { expanded = !expanded },
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
            .fillMaxWidth()
            .testTag("dept_efficiency_banner_${departmentId.name.lowercase()}")
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = bg
                    ) {
                        Text(
                            text = "${item.efficiencyPct}%",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = fg,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Eficiencia · ${item.title}",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = item.headline,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Spacer(Modifier.width(6.dp))
                if (item.trendLabel.isNotBlank()) {
                    StatusPill(label = item.trendLabel, containerColor = tBg, contentColor = tFg)
                }
                Icon(
                    imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = if (expanded) "Ocultar indicadores" else "Ver indicadores",
                    modifier = Modifier.padding(start = 4.dp)
                )
            }
            LinearProgressIndicator(
                progress = { item.efficiencyPct / 100f },
                color = fg,
                trackColor = bg.copy(alpha = 0.4f),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(5.dp)
            )
            if (expanded) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    item.metrics.forEach { m ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            modifier = Modifier.weight(1f)
                        ) {
                            Column(modifier = Modifier.padding(8.dp)) {
                                Text(
                                    text = m.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = m.value,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
