package com.kalpe.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.HealthAndSafety
import androidx.compose.material.icons.rounded.LocalHospital
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kalpe.app.data.model.EppRecordType
import com.kalpe.app.data.model.SslRecord
import com.kalpe.app.data.network.BcvRateService
import com.kalpe.app.data.util.SearchUtils
import com.kalpe.app.ui.components.ErpEmptyState
import com.kalpe.app.ui.components.KpiCard
import com.kalpe.app.ui.components.StatusPill
import com.kalpe.app.ui.theme.AmberContainer
import com.kalpe.app.ui.theme.AmberTertiary
import com.kalpe.app.ui.theme.CrimsonContainer
import com.kalpe.app.ui.theme.CrimsonDanger
import com.kalpe.app.ui.theme.CyanContainer
import com.kalpe.app.ui.theme.CyanSecondary
import com.kalpe.app.ui.theme.EmeraldContainer
import com.kalpe.app.ui.theme.EmeraldSuccess
import com.kalpe.app.ui.theme.NavyContainer
import com.kalpe.app.ui.theme.NavyPrimary
import com.kalpe.app.ui.theme.kalpeColors
import com.kalpe.app.viewmodel.ErpWorkspaceSnapshot
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.concurrent.TimeUnit

private enum class SslPillarFilter(val code: String, val label: String) {
    ALL("ALL", "Todos"),
    RIESGO_EXAMEN("RIESGO_EXAMEN", "Riesgos Art.56 / Exámenes"),
    ACCIDENTE_INPSASEL("ACCIDENTE_INPSASEL", "Accidentes INPSASEL"),
    COMITE_CSSL("COMITE_CSSL", "Comité SSL / Delegados"),
    VIGENCIA_EPP("VIGENCIA_EPP", "Vigencia EPP (>150d)")
}

private val SSL_RECORD_CATEGORIES = listOf(
    "RIESGO_NOTIFICACION" to "Notif. Riesgos (Art. 56)",
    "EXAMEN_MEDICO" to "Examen Médico Ocupacional",
    "INDUCCION_SSL" to "Inducción / Charla LOPCYMAT",
    "ACCIDENTE_LABORAL" to "Accidente Laboral (INPSASEL)",
    "INCIDENTE_LABORAL" to "Incidente / Casi-Accidente",
    "COMITE_SSL_ACTA" to "Acta Comité SSL (CSSL)",
    "DELEGADO_PREVENCION" to "Delegado de Prevención",
    "INSPECCION_SSL" to "Inspección Condiciones SSL"
)

private fun categoryDisplayLabel(code: String): String =
    SSL_RECORD_CATEGORIES.firstOrNull { it.first.equals(code, ignoreCase = true) }?.second ?: code

private fun daysSinceIsoOrSlashDate(raw: String): Long? {
    val clean = raw.trim().take(10)
    if (clean.length < 8) return null
    val patterns = listOf("yyyy-MM-dd", "dd/MM/yyyy", "yyyy/MM/dd")
    for (p in patterns) {
        val parsed = runCatching { SimpleDateFormat(p, Locale.US).apply { isLenient = false }.parse(clean) }.getOrNull()
        if (parsed != null) {
            val diff = System.currentTimeMillis() - parsed.time
            return TimeUnit.MILLISECONDS.toDays(diff).coerceAtLeast(0L)
        }
    }
    return null
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SslLopcymatSection(
    snapshot: ErpWorkspaceSnapshot,
    searchQuery: String,
    onSaveSslRecord: (
        existingId: String?,
        companyId: String,
        category: String,
        recordCode: String,
        title: String,
        workerId: String,
        workerName: String,
        workerCedula: String,
        workCenter: String,
        eventDate: String,
        expiryDate: String,
        severity: String,
        status: String,
        inpsasel60MinDone: Boolean,
        inpsasel24HrDone: Boolean,
        inpsaselRefCode: String,
        medicalResult: String,
        responsibleName: String,
        details: String,
        correctiveActions: String,
        notes: String
    ) -> Unit,
    onDeleteSslRecord: (String) -> Unit
) {
    val company = snapshot.activeCompany
    val companyId = company?.id.orEmpty()
    var pillarFilter by remember { mutableStateOf(SslPillarFilter.ALL) }
    var editingRecord by remember { mutableStateOf<SslRecord?>(null) }
    var showEditorDialog by remember { mutableStateOf(false) }

    val records = snapshot.sslRecords
    val pendingInpsaselAccidents = remember(records) {
        records.filter {
            it.effectiveCategory().equals("ACCIDENTE_LABORAL", ignoreCase = true) &&
                (!it.effectiveInpsasel60() || !it.effectiveInpsasel24())
        }
    }

    // Automatic EPP replacement alerts based on active workers' last ENTREGA record (>150d warning, >180d overdue)
    val eppAlerts = remember(snapshot.workers, snapshot.eppRecords) {
        val activeWorkers = snapshot.workers.filter { it.isActive() }
        val entregasByWorker = snapshot.eppRecords
            .filter { it.recordType.equals(EppRecordType.ENTREGA.code, ignoreCase = true) }
            .groupBy { it.workerId.ifBlank { it.workerCedula.ifBlank { it.workerName } } }
        activeWorkers.mapNotNull { w ->
            val keyMatches = entregasByWorker[w.id].orEmpty()
                .ifEmpty { entregasByWorker[w.cedula].orEmpty() }
                .ifEmpty { entregasByWorker[w.fullName].orEmpty() }
            val latest = keyMatches.maxByOrNull { it.createdAt?.seconds ?: 0L }
            val days = latest?.createdAt?.seconds?.let { sec ->
                TimeUnit.SECONDS.toDays(((System.currentTimeMillis() / 1000L) - sec).coerceAtLeast(0L))
            } ?: daysSinceIsoOrSlashDate(w.hireDate)
            when {
                latest == null -> Triple(w, "SIN_DOTACION", days ?: 0L)
                (days ?: 0L) >= 180L -> Triple(w, "VENCIDO", days ?: 180L)
                (days ?: 0L) >= 150L -> Triple(w, "POR_VENCER", days ?: 150L)
                else -> null
            }
        }.sortedByDescending { it.third }
    }

    val filteredRecords = remember(records, pillarFilter, searchQuery) {
        records.filter { rec ->
            val cat = rec.effectiveCategory().uppercase(Locale.ROOT)
            val matchesPillar = when (pillarFilter) {
                SslPillarFilter.ALL -> true
                SslPillarFilter.RIESGO_EXAMEN -> cat in setOf("RIESGO_NOTIFICACION", "EXAMEN_MEDICO", "INDUCCION_SSL")
                SslPillarFilter.ACCIDENTE_INPSASEL -> cat in setOf("ACCIDENTE_LABORAL", "INCIDENTE_LABORAL")
                SslPillarFilter.COMITE_CSSL -> cat in setOf("COMITE_SSL_ACTA", "DELEGADO_PREVENCION", "INSPECCION_SSL")
                SslPillarFilter.VIGENCIA_EPP -> false
            }
            matchesPillar && SearchUtils.matchesNormalized(
                searchQuery,
                rec.recordCode, rec.title, rec.workerName, rec.workerCedula,
                rec.effectiveWorkCenter(), rec.effectiveInpsaselCode(), rec.effectiveDetails()
            )
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("ssl_lopcymat_section"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "Seguridad y Salud Laboral (LOPCYMAT)",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        "Art. 56 Riesgos • Exámenes • Accidentes INPSASEL (60m/24h) • Comité CSSL • Vigencia EPP",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (company != null) {
                    Button(
                        onClick = { editingRecord = null; showEditorDialog = true },
                        modifier = Modifier.heightIn(min = 48.dp).testTag("ssl_add_record_button")
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Nuevo")
                    }
                }
            }
        }

        if (pendingInpsaselAccidents.isNotEmpty()) {
            item {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = CrimsonContainer,
                    border = BorderStroke(1.dp, CrimsonDanger.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = CrimsonDanger)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "ALERTA INPSASEL (Art. 73 LOPCYMAT)",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = CrimsonDanger
                            )
                            Text(
                                "${pendingInpsaselAccidents.size} accidente(s) laboral(es) con notificación de 60 min o declaración formal 24h pendiente.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }
        }

        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                KpiCard(
                    title = "Registros LOPCYMAT",
                    value = "${records.size}",
                    subtitle = "${pendingInpsaselAccidents.size} alertas INPSASEL",
                    icon = Icons.Rounded.HealthAndSafety,
                    accentColor = if (pendingInpsaselAccidents.isNotEmpty()) CrimsonDanger else kalpeColors.navy,
                    modifier = Modifier.weight(1f)
                )
                KpiCard(
                    title = "Reposición EPP",
                    value = "${eppAlerts.size}",
                    subtitle = "Sin dotación o >150 días",
                    icon = Icons.Rounded.Shield,
                    accentColor = if (eppAlerts.isNotEmpty()) AmberTertiary else EmeraldSuccess,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        item {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                SslPillarFilter.entries.forEach { pf ->
                    val badge = when (pf) {
                        SslPillarFilter.ALL -> " (${records.size})"
                        SslPillarFilter.VIGENCIA_EPP -> " (${eppAlerts.size})"
                        else -> ""
                    }
                    FilterChip(
                        selected = pillarFilter == pf,
                        onClick = { pillarFilter = pf },
                        label = { Text("${pf.label}$badge") },
                        modifier = Modifier.testTag("ssl_filter_${pf.code.lowercase()}")
                    )
                }
            }
        }

        if (pillarFilter == SslPillarFilter.VIGENCIA_EPP) {
            if (eppAlerts.isEmpty()) {
                item {
                    ErpEmptyState(
                        icon = Icons.Rounded.CheckCircle,
                        title = "Todo el personal activo con EPP vigente",
                        subtitle = "No hay operarios sin dotación ni con entregas vencidas (>150 días)."
                    )
                }
            } else {
                items(eppAlerts, key = { it.first.id }) { (worker, alertType, days) ->
                    val (bg, fg, lbl) = when (alertType) {
                        "VENCIDO" -> Triple(CrimsonContainer, CrimsonDanger, "VENCIDO ($days días)")
                        "POR_VENCER" -> Triple(AmberContainer, AmberTertiary, "PRÓX. REPOSICIÓN ($days días)")
                        else -> Triple(CrimsonContainer, CrimsonDanger, "SIN DOTACIÓN EPP")
                    }
                    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(worker.fullName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                    Text(
                                        "C.I. ${worker.cedula.ifBlank { "N/D" }} • ${worker.role} • ${worker.workCenter.ifBlank { "Sin sede" }}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                StatusPill(lbl, bg, fg)
                            }
                            Text(
                                "Tallas: Camisa ${worker.shirtSize.ifBlank { "-" }} • Pantalón ${worker.pantsSize.ifBlank { "-" }} • Botas ${worker.bootSize.ifBlank { "-" }}",
                                style = MaterialTheme.typography.labelSmall,
                                color = kalpeColors.slate
                            )
                        }
                    }
                }
            }
        } else {
            if (filteredRecords.isEmpty()) {
                item {
                    ErpEmptyState(
                        icon = Icons.Rounded.LocalHospital,
                        title = "Sin registros en Seguridad y Salud Laboral",
                        subtitle = "Registra Notificaciones de Riesgo (Art. 56), Exámenes Médicos, Accidentes INPSASEL o Actas del Comité SSL."
                    )
                }
            } else {
                items(filteredRecords, key = { it.id }) { rec ->
                    val isAccident = rec.effectiveCategory().equals("ACCIDENTE_LABORAL", ignoreCase = true)
                    val (stBg, stFg) = when (rec.status.uppercase(Locale.ROOT)) {
                        "CERRADO", "VIGENTE", "APTO", "DECLARADO" -> EmeraldContainer to EmeraldSuccess
                        "PENDIENTE", "ABIERTO", "EN_INVESTIGACION" -> AmberContainer to AmberTertiary
                        else -> CrimsonContainer to CrimsonDanger
                    }
                    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.Top
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        "${rec.recordCode.ifBlank { "SSL" }} — ${rec.title}",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        categoryDisplayLabel(rec.effectiveCategory()),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = kalpeColors.navy
                                    )
                                }
                                StatusPill(rec.status.ifBlank { "VIGENTE" }, stBg, stFg)
                            }
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                if (rec.workerName.isNotBlank()) {
                                    StatusPill(
                                        "${rec.workerName}${rec.workerCedula.takeIf { it.isNotBlank() }?.let { " ($it)" } ?: ""}",
                                        NavyContainer,
                                        NavyPrimary
                                    )
                                }
                                if (rec.effectiveWorkCenter().isNotBlank()) {
                                    StatusPill(rec.effectiveWorkCenter(), CyanContainer, CyanSecondary)
                                }
                                if (rec.effectiveDate().isNotBlank()) {
                                    StatusPill("Fecha: ${rec.effectiveDate()}", NavyContainer, NavyPrimary)
                                }
                                if (rec.effectiveExpiry().isNotBlank()) {
                                    StatusPill("Vence: ${rec.effectiveExpiry()}", AmberContainer, AmberTertiary)
                                }
                                if (rec.effectiveMedical().isNotBlank()) {
                                    StatusPill("Aptitud: ${rec.effectiveMedical()}", EmeraldContainer, EmeraldSuccess)
                                }
                            }
                            if (isAccident) {
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    StatusPill(
                                        if (rec.effectiveInpsasel60()) "INPSASEL 60 min: OK" else "PENDIENTE 60 min INPSASEL",
                                        if (rec.effectiveInpsasel60()) EmeraldContainer else CrimsonContainer,
                                        if (rec.effectiveInpsasel60()) EmeraldSuccess else CrimsonDanger
                                    )
                                    StatusPill(
                                        if (rec.effectiveInpsasel24()) "Declaración 24h: OK" else "PENDIENTE Declaración 24h",
                                        if (rec.effectiveInpsasel24()) EmeraldContainer else CrimsonContainer,
                                        if (rec.effectiveInpsasel24()) EmeraldSuccess else CrimsonDanger
                                    )
                                    if (rec.effectiveInpsaselCode().isNotBlank()) {
                                        StatusPill("Ref: ${rec.effectiveInpsaselCode()}", NavyContainer, NavyPrimary)
                                    }
                                }
                            }
                            if (rec.effectiveDetails().isNotBlank()) {
                                Text(rec.effectiveDetails(), style = MaterialTheme.typography.bodySmall, maxLines = 3, overflow = TextOverflow.Ellipsis)
                            }
                            if (rec.correctiveActions.isNotBlank()) {
                                Text(
                                    "Acciones correctivas: ${rec.correctiveActions}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = kalpeColors.slate
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedButton(
                                    onClick = { editingRecord = rec; showEditorDialog = true },
                                    modifier = Modifier.heightIn(min = 48.dp)
                                ) {
                                    Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Editar")
                                }
                                Spacer(Modifier.width(6.dp))
                                IconButton(onClick = { onDeleteSslRecord(rec.id) }) {
                                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Eliminar registro SSL", tint = CrimsonDanger)
                                }
                            }
                        }
                    }
                }
            }
        }
        item { Spacer(Modifier.height(72.dp)) }
    }

    if (showEditorDialog && company != null) {
        SslRecordEditorDialog(
            existing = editingRecord,
            companyId = companyId,
            workers = snapshot.workers,
            clients = snapshot.clients,
            onDismiss = { showEditorDialog = false },
            onSave = { cat, code, title, wId, wName, wCed, wc, evDate, expDate, sev, st, i60, i24, iRef, med, resp, det, corr, notes ->
                onSaveSslRecord(
                    editingRecord?.id, companyId, cat, code, title, wId, wName, wCed, wc,
                    evDate, expDate, sev, st, i60, i24, iRef, med, resp, det, corr, notes
                )
                showEditorDialog = false
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SslRecordEditorDialog(
    existing: SslRecord?,
    companyId: String,
    workers: List<com.kalpe.app.data.model.Worker>,
    clients: List<com.kalpe.app.data.model.ClientSite>,
    onDismiss: () -> Unit,
    onSave: (
        category: String,
        recordCode: String,
        title: String,
        workerId: String,
        workerName: String,
        workerCedula: String,
        workCenter: String,
        eventDate: String,
        expiryDate: String,
        severity: String,
        status: String,
        inpsasel60MinDone: Boolean,
        inpsasel24HrDone: Boolean,
        inpsaselRefCode: String,
        medicalResult: String,
        responsibleName: String,
        details: String,
        correctiveActions: String,
        notes: String
    ) -> Unit
) {
    val today = remember { BcvRateService.todayIso() }
    var category by remember { mutableStateOf(existing?.effectiveCategory() ?: "RIESGO_NOTIFICACION") }
    var recordCode by remember { mutableStateOf(existing?.recordCode ?: "") }
    var title by remember { mutableStateOf(existing?.title ?: "") }
    var selectedWorkerId by remember { mutableStateOf(existing?.workerId ?: "") }
    var workerName by remember { mutableStateOf(existing?.workerName ?: "") }
    var workerCedula by remember { mutableStateOf(existing?.workerCedula ?: "") }
    var workCenter by remember { mutableStateOf(existing?.effectiveWorkCenter() ?: "") }
    var eventDate by remember { mutableStateOf(existing?.effectiveDate()?.ifBlank { today } ?: today) }
    var expiryDate by remember { mutableStateOf(existing?.effectiveExpiry() ?: "") }
    var severity by remember { mutableStateOf(existing?.severity ?: "LEVE") }
    var status by remember { mutableStateOf(existing?.status?.ifBlank { "VIGENTE" } ?: "VIGENTE") }
    var inpsasel60 by remember { mutableStateOf(existing?.effectiveInpsasel60() ?: false) }
    var inpsasel24 by remember { mutableStateOf(existing?.effectiveInpsasel24() ?: false) }
    var inpsaselRef by remember { mutableStateOf(existing?.effectiveInpsaselCode() ?: "") }
    var medicalResult by remember { mutableStateOf(existing?.effectiveMedical() ?: "") }
    var responsibleName by remember { mutableStateOf(existing?.responsibleName ?: "") }
    var details by remember { mutableStateOf(existing?.effectiveDetails() ?: "") }
    var correctiveActions by remember { mutableStateOf(existing?.correctiveActions ?: "") }
    var notes by remember { mutableStateOf(existing?.notes ?: "") }
    var showWorkerPicker by remember { mutableStateOf(false) }

    val isAccident = category.equals("ACCIDENTE_LABORAL", ignoreCase = true) || category.equals("INCIDENTE_LABORAL", ignoreCase = true)
    val isMedical = category.equals("EXAMEN_MEDICO", ignoreCase = true)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Nuevo Registro LOPCYMAT / SSL" else "Editar ${existing.recordCode}") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Tipo de Registro LOPCYMAT:", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    SSL_RECORD_CATEGORIES.forEach { (code, lbl) ->
                        FilterChip(
                            selected = category.equals(code, ignoreCase = true),
                            onClick = { category = code },
                            label = { Text(lbl) }
                        )
                    }
                }
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Título / Concepto *") },
                    placeholder = { Text("Ej. Notificación de Riesgos Operario / Acta CSSL Mensual") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("ssl_title_input")
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = recordCode, onValueChange = { recordCode = it }, label = { Text("Código (opc.)") }, singleLine = true, modifier = Modifier.weight(0.9f))
                    OutlinedTextField(value = eventDate, onValueChange = { eventDate = it }, label = { Text("Fecha") }, singleLine = true, modifier = Modifier.weight(1.1f))
                }
                OutlinedTextField(
                    value = expiryDate,
                    onValueChange = { expiryDate = it },
                    label = { Text("Próximo Vencimiento / Revisión (AAAA-MM-DD)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (workers.isNotEmpty()) {
                    OutlinedButton(
                        onClick = { showWorkerPicker = !showWorkerPicker },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(workerName.ifBlank { "Seleccionar Trabajador de Nómina (opcional)..." }, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    if (showWorkerPicker) {
                        Column(
                            modifier = Modifier.fillMaxWidth().heightIn(max = 140.dp).verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            workers.filter { it.isActive() }.take(40).forEach { w ->
                                Surface(
                                    onClick = {
                                        selectedWorkerId = w.id
                                        workerName = w.fullName
                                        workerCedula = w.cedula
                                        if (workCenter.isBlank()) workCenter = w.workCenter
                                        showWorkerPicker = false
                                    },
                                    shape = RoundedCornerShape(8.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text("${w.fullName} • ${w.cedula} (${w.workCenter})", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(8.dp))
                                }
                            }
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = workerName, onValueChange = { workerName = it }, label = { Text("Trabajador / Delegado") }, singleLine = true, modifier = Modifier.weight(1.2f))
                    OutlinedTextField(value = workerCedula, onValueChange = { workerCedula = it }, label = { Text("Cédula") }, singleLine = true, modifier = Modifier.weight(0.8f))
                }
                OutlinedTextField(
                    value = workCenter,
                    onValueChange = { workCenter = it },
                    label = { Text("Sede / Centro de Trabajo") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (isMedical) {
                    Text("Aptitud Médica:", style = MaterialTheme.typography.labelMedium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("APTO", "APTO CON RESTRICCIONES", "NO APTO", "PENDIENTE").forEach { m ->
                            FilterChip(selected = medicalResult.equals(m, ignoreCase = true), onClick = { medicalResult = m }, label = { Text(m) })
                        }
                    }
                }
                if (isAccident) {
                    Text("Cumplimiento INPSASEL (Art. 73 LOPCYMAT):", style = MaterialTheme.typography.labelMedium, color = CrimsonDanger, fontWeight = FontWeight.Bold)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = inpsasel60, onCheckedChange = { inpsasel60 = it })
                        Text("Notificación Inmediata INPSASEL (< 60 minutos)", style = MaterialTheme.typography.bodySmall)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = inpsasel24, onCheckedChange = { inpsasel24 = it })
                        Text("Declaración Formal INPSASEL (< 24 horas)", style = MaterialTheme.typography.bodySmall)
                    }
                    OutlinedTextField(
                        value = inpsaselRef,
                        onValueChange = { inpsaselRef = it },
                        label = { Text("N° Comprobante / Código INPSASEL") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text("Gravedad:", style = MaterialTheme.typography.labelMedium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("LEVE", "MODERADO", "GRAVE", "MUY_GRAVE").forEach { s ->
                            FilterChip(selected = severity.equals(s, ignoreCase = true), onClick = { severity = s }, label = { Text(s) })
                        }
                    }
                }
                Text("Estado:", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("VIGENTE", "PENDIENTE", "EN_INVESTIGACION", "CERRADO", "VENCIDO").forEach { st ->
                        FilterChip(selected = status.equals(st, ignoreCase = true), onClick = { status = st }, label = { Text(st) })
                    }
                }
                OutlinedTextField(
                    value = responsibleName,
                    onValueChange = { responsibleName = it },
                    label = { Text("Responsable SSL / Médico / Inspector") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = details,
                    onValueChange = { details = it },
                    label = { Text("Hallazgos / Riesgos Notificados / Descripción") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = correctiveActions,
                    onValueChange = { correctiveActions = it },
                    label = { Text("Medidas Preventivas / Acciones Correctivas") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Observaciones adicionales") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(
                        category, recordCode, title, selectedWorkerId, workerName, workerCedula,
                        workCenter, eventDate, expiryDate, severity, status, inpsasel60, inpsasel24,
                        inpsaselRef, medicalResult, responsibleName, details, correctiveActions, notes
                    )
                },
                enabled = title.trim().length >= 2 && companyId.isNotBlank(),
                modifier = Modifier.testTag("ssl_save_record_button")
            ) {
                Text("Guardar Registro")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}
