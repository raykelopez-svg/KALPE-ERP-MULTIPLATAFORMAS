package com.kalpe.app.ui.screens

import com.kalpe.app.ui.theme.kalpeColors
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kalpe.app.data.model.CandidateStage
import com.kalpe.app.data.model.ClientSite
import com.kalpe.app.data.model.PayrollRecord
import com.kalpe.app.data.model.PayrollSettlementReason
import com.kalpe.app.data.model.PayrollStatus
import com.kalpe.app.data.model.ReceptionLogDirection
import com.kalpe.app.data.model.ReceptionLogEntry
import com.kalpe.app.data.model.ReceptionLogType
import com.kalpe.app.data.model.ReceptionStatus
import com.kalpe.app.data.model.RecruitmentCandidate
import com.kalpe.app.data.model.Worker
import com.kalpe.app.data.model.WorkerLoan
import com.kalpe.app.data.network.BcvRateService
import com.kalpe.app.data.util.GeoDistanceHelper
import com.kalpe.app.data.util.SearchUtils
import com.kalpe.app.ui.components.formatBs
import com.kalpe.app.ui.components.formatUsd
import com.kalpe.app.ui.theme.CyanContainer
import com.kalpe.app.ui.theme.CyanSecondary
import com.kalpe.app.ui.theme.NavyContainer
import com.kalpe.app.ui.theme.NavyPrimary
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class PayrollDialogInput(
    val existingId: String?,
    val worker: Worker?,
    val workerCedula: String,
    val workerName: String,
    val role: String,
    val workCenter: String,
    val periodLabel: String,
    val periodMonth: String,
    val baseSalaryUsd: Double,
    val cestaticketUsd: Double,
    val nonSalaryBonusesUsd: Double,
    val weekendHolidayBonusUsd: Double,
    val vacationPayUsd: Double,
    val prestacionesUsd: Double,
    val liquidationUsd: Double,
    val bonusesUsd: Double,
    val deductionsUsd: Double,
    val settlementReason: PayrollSettlementReason,
    val weekendDaysWorked: Int,
    val holidaysWorked: Int,
    val paymentRef: String,
    val status: PayrollStatus,
    val notes: String
)

data class CandidateDialogInput(
    val existingId: String?,
    val fullName: String,
    val cedula: String,
    val phone: String,
    val email: String,
    val targetRole: String,
    val targetWorkCenter: String,
    val stage: CandidateStage,
    val interviewNotes: String,
    val salaryExpectationUsd: Double,
    val address: String,
    val decisionReason: String,
    val interviewDate: String,
    val technicalTestScore: Int,
    val technicalTestNotes: String,
    val medicalExamStatus: String,
    val medicalExamNotes: String,
    val declaredShirtSize: String,
    val declaredPantsSize: String,
    val declaredBootSize: String,
    val fittedShirtSize: String,
    val fittedPantsSize: String,
    val fittedBootSize: String,
    val uniformCondition: String,
    val uniformRequestedToWarehouse: Boolean
)

data class ReceptionDialogInput(
    val existingId: String?,
    val logDate: String,
    val logTime: String,
    val entryType: ReceptionLogType,
    val direction: ReceptionLogDirection,
    val linkedModule: String,
    val documentRef: String,
    val validated: Boolean,
    val personName: String,
    val organization: String,
    val phone: String,
    val targetDepartment: String,
    val subject: String,
    val status: ReceptionStatus,
    val handledBy: String,
    val notes: String
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PayrollEditorDialog(
    existing: PayrollRecord?,
    workers: List<Worker>,
    workerLoans: List<WorkerLoan>,
    clients: List<ClientSite>,
    companyShortName: String,
    bcvRate: Double,
    weekendSiteNames: Set<String>,
    onDismiss: () -> Unit,
    onSave: (PayrollDialogInput) -> Unit
) {
    val currentMonth = remember { BcvRateService.todayIso().take(7) }
    var selectedWorker by remember { mutableStateOf(workers.firstOrNull { it.id == existing?.workerId }) }
    var showWorkerMenu by remember { mutableStateOf(false) }
    var workerSearch by remember { mutableStateOf("") }
    var showClientMenu by remember { mutableStateOf(false) }
    var clientSearch by remember { mutableStateOf("") }
    val filteredWorkers = remember(workers, workerSearch) {
        workers.filter { SearchUtils.matchesNormalized(workerSearch, it.fullName, it.cedula, it.role, it.workCenter) }
    }
    val filteredClients = remember(clients, clientSearch) {
        clients.filter { SearchUtils.matchesNormalized(clientSearch, it.name, it.address, it.assignedLeaderName) }
    }
    var workerName by remember { mutableStateOf(existing?.workerName ?: "") }
    var workerCedula by remember { mutableStateOf(existing?.workerCedula ?: "") }
    var role by remember { mutableStateOf(existing?.role ?: "") }
    var workCenter by remember { mutableStateOf(existing?.workCenter ?: "") }
    var periodLabel by remember { mutableStateOf(existing?.periodLabel ?: "1ra Quincena") }
    var periodMonth by remember { mutableStateOf(existing?.periodMonth?.ifBlank { currentMonth } ?: currentMonth) }
    var reason by remember { mutableStateOf(existing?.reasonEnum() ?: PayrollSettlementReason.REGULAR) }

    var baseText by remember { mutableStateOf(existing?.baseSalaryUsd?.takeIf { it > 0 }?.toString() ?: "") }
    var cestaText by remember { mutableStateOf(existing?.cestaticketUsd?.takeIf { it > 0 }?.toString() ?: "40") }
    var nonSalText by remember { mutableStateOf(existing?.nonSalaryBonusesUsd?.takeIf { it > 0 }?.toString() ?: "0") }
    var weekendDaysText by remember { mutableStateOf(existing?.weekendDaysWorked?.takeIf { it > 0 }?.toString() ?: "0") }
    var holidaysText by remember { mutableStateOf(existing?.holidaysWorked?.takeIf { it > 0 }?.toString() ?: "0") }
    var weekendBonusText by remember { mutableStateOf(existing?.weekendHolidayBonusUsd?.takeIf { it > 0 }?.toString() ?: "0") }
    var vacationText by remember { mutableStateOf(existing?.vacationPayUsd?.takeIf { it > 0 }?.toString() ?: "0") }
    var prestacionesText by remember { mutableStateOf(existing?.prestacionesUsd?.takeIf { it > 0 }?.toString() ?: "0") }
    var liquidationText by remember { mutableStateOf(existing?.liquidationUsd?.takeIf { it > 0 }?.toString() ?: "0") }
    var bonusText by remember { mutableStateOf(existing?.bonusesUsd?.takeIf { it > 0 }?.toString() ?: "0") }
    var dedText by remember { mutableStateOf(existing?.deductionsUsd?.takeIf { it > 0 }?.toString() ?: "0") }

    var paymentRef by remember { mutableStateOf(existing?.paymentRef ?: "") }
    var status by remember { mutableStateOf(existing?.statusEnum() ?: PayrollStatus.BORRADOR) }
    var notes by remember { mutableStateOf(existing?.notes ?: "") }

    val base = baseText.replace(',', '.').toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
    val cesta = cestaText.replace(',', '.').toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
    val nonSal = nonSalText.replace(',', '.').toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
    val wkBonus = weekendBonusText.replace(',', '.').toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
    val vac = vacationText.replace(',', '.').toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
    val prest = prestacionesText.replace(',', '.').toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
    val liq = liquidationText.replace(',', '.').toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
    val bonus = bonusText.replace(',', '.').toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
    val ded = dedText.replace(',', '.').toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
    val net = (base + cesta + nonSal + wkBonus + vac + prest + liq + bonus - ded).coerceAtLeast(0.0)

    val activeLoan = remember(selectedWorker, workerLoans) {
        selectedWorker?.let { w ->
            workerLoans.firstOrNull { it.isCurrentlyActive() && it.workerId == w.id }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Nuevo Recibo / Liquidación Nómina" else "Editar Nómina") },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (workers.isNotEmpty()) {
                    Box {
                        OutlinedButton(onClick = { showWorkerMenu = true }, modifier = Modifier.fillMaxWidth()) {
                            Text(selectedWorker?.let { "${it.fullName} (${it.cedula})" } ?: "Seleccionar Trabajador ($companyShortName)", modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = null)
                        }
                        DropdownMenu(expanded = showWorkerMenu, onDismissRequest = { showWorkerMenu = false }) {
                            OutlinedTextField(
                                value = workerSearch,
                                onValueChange = { workerSearch = it },
                                placeholder = { Text("Buscar trabajador o cédula...") },
                                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                            filteredWorkers.take(40).forEach { w ->
                                DropdownMenuItem(
                                    text = { Text("${w.fullName} • ${w.cedula} (${w.role})") },
                                    onClick = {
                                        selectedWorker = w
                                        workerName = w.fullName
                                        workerCedula = w.cedula
                                        role = w.role
                                        workCenter = w.workCenter.ifBlank { companyShortName }
                                        showWorkerMenu = false
                                    }
                                )
                            }
                        }
                    }
                }
                if (activeLoan != null) {
                    Surface(shape = RoundedCornerShape(8.dp), color = kalpeColors.slateContainer.copy(alpha = 0.6f), modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = "Prestado operativamente a ${activeLoan.borrowingCompanyName} (${activeLoan.targetClientName.ifBlank { activeLoan.durationEnum().label }}) — su nómina sigue bajo $companyShortName.",
                            style = MaterialTheme.typography.labelSmall,
                            color = kalpeColors.slate,
                            modifier = Modifier.padding(8.dp)
                        )
                    }
                }
                OutlinedTextField(value = workerName, onValueChange = { workerName = it }, label = { Text("Nombre Trabajador *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                if (clients.isNotEmpty()) {
                    Box {
                        OutlinedButton(onClick = { showClientMenu = true }, modifier = Modifier.fillMaxWidth()) {
                            Text(workCenter.ifBlank { "Cliente / Estructura (o Backup)" }, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = null)
                        }
                        DropdownMenu(expanded = showClientMenu, onDismissRequest = { showClientMenu = false }) {
                            OutlinedTextField(
                                value = clientSearch,
                                onValueChange = { clientSearch = it },
                                placeholder = { Text("Buscar cliente...") },
                                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                            DropdownMenuItem(
                                text = { Text("BACKUP ($companyShortName)") },
                                onClick = { workCenter = "BACKUP ($companyShortName)"; showClientMenu = false }
                            )
                            filteredClients.take(40).forEach { c ->
                                DropdownMenuItem(
                                    text = { Text(c.name) },
                                    onClick = { workCenter = c.name; showClientMenu = false }
                                )
                            }
                        }
                    }
                }
                if (workCenter in weekendSiteNames) {
                    Surface(shape = RoundedCornerShape(8.dp), color = kalpeColors.navyContainer, modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = "Operaciones reporta turno de Fines de Semana / Feriados activo en $workCenter.",
                            style = MaterialTheme.typography.labelSmall,
                            color = kalpeColors.navy,
                            modifier = Modifier.padding(8.dp)
                        )
                    }
                }

                Text("Concepto / Motivo:", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    PayrollSettlementReason.entries.forEach { r ->
                        FilterChip(selected = reason == r, onClick = { reason = r }, label = { Text(r.label) })
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = workerCedula, onValueChange = { workerCedula = it }, label = { Text("Cédula") }, singleLine = true, modifier = Modifier.weight(0.9f))
                    OutlinedTextField(value = periodMonth, onValueChange = { periodMonth = it }, label = { Text("Mes YYYY-MM") }, singleLine = true, modifier = Modifier.weight(0.95f))
                    OutlinedTextField(value = periodLabel, onValueChange = { periodLabel = it }, label = { Text("Quincena *") }, singleLine = true, modifier = Modifier.weight(1.1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = baseText, onValueChange = { baseText = it }, label = { Text("Salario Base $") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = cestaText, onValueChange = { cestaText = it }, label = { Text("Cestaticket $") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = nonSalText, onValueChange = { nonSalText = it }, label = { Text("Bono No Sal. $") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = weekendDaysText, onValueChange = { weekendDaysText = it.filter(Char::isDigit) }, label = { Text("Días Fin Sem.") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = holidaysText, onValueChange = { holidaysText = it.filter(Char::isDigit) }, label = { Text("Días Feriados") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = weekendBonusText, onValueChange = { weekendBonusText = it }, label = { Text("Pago Fin/Fer $") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.weight(1.1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = vacationText, onValueChange = { vacationText = it }, label = { Text("Vacaciones $") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = prestacionesText, onValueChange = { prestacionesText = it }, label = { Text("Prestac. $") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = liquidationText, onValueChange = { liquidationText = it }, label = { Text("Liquidac. $") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = bonusText, onValueChange = { bonusText = it }, label = { Text("Otros Bonos $") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = dedText, onValueChange = { dedText = it }, label = { Text("Deducciones $") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.weight(1f))
                }

                Surface(shape = RoundedCornerShape(8.dp), color = kalpeColors.navyContainer, modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "Neto Total: ${formatUsd(net)} (${formatBs(net, bcvRate)})",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = kalpeColors.navy,
                        modifier = Modifier.padding(10.dp)
                    )
                }
                OutlinedTextField(value = paymentRef, onValueChange = { paymentRef = it }, label = { Text("Referencia de pago") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    PayrollStatus.entries.forEach { st ->
                        FilterChip(selected = status == st, onClick = { status = st }, label = { Text(st.label) })
                    }
                }
                OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("Observaciones (ej. Reenganche / Renuncia / Finiquito)") }, maxLines = 2, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(
                        PayrollDialogInput(
                            existingId = existing?.id,
                            worker = selectedWorker,
                            workerCedula = workerCedula,
                            workerName = workerName,
                            role = role,
                            workCenter = workCenter,
                            periodLabel = periodLabel,
                            periodMonth = periodMonth.trim(),
                            baseSalaryUsd = base,
                            cestaticketUsd = cesta,
                            nonSalaryBonusesUsd = nonSal,
                            weekendHolidayBonusUsd = wkBonus,
                            vacationPayUsd = vac,
                            prestacionesUsd = prest,
                            liquidationUsd = liq,
                            bonusesUsd = bonus,
                            deductionsUsd = ded,
                            settlementReason = reason,
                            weekendDaysWorked = weekendDaysText.toIntOrNull() ?: 0,
                            holidaysWorked = holidaysText.toIntOrNull() ?: 0,
                            paymentRef = paymentRef,
                            status = status,
                            notes = notes
                        )
                    )
                },
                enabled = workerName.trim().length >= 2 && periodLabel.trim().length >= 2,
                modifier = Modifier.testTag("payroll_save_button")
            ) { Text("Guardar") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CandidateEditorDialog(
    existing: RecruitmentCandidate?,
    clients: List<ClientSite>,
    onDismiss: () -> Unit,
    onSave: (CandidateDialogInput) -> Unit
) {
    var fullName by remember { mutableStateOf(existing?.fullName ?: "") }
    var cedula by remember { mutableStateOf(existing?.cedula ?: "V-") }
    var phone by remember { mutableStateOf(existing?.phone ?: "") }
    var email by remember { mutableStateOf(existing?.email ?: "") }
    var address by remember { mutableStateOf(existing?.address ?: "") }
    var targetRole by remember { mutableStateOf(existing?.targetRole ?: "OPERARIO") }
    var targetWorkCenter by remember { mutableStateOf(existing?.targetWorkCenter ?: "") }
    var showClientMenu by remember { mutableStateOf(false) }
    var stage by remember { mutableStateOf(existing?.stageEnum() ?: CandidateStage.ENTREVISTA) }
    var interviewDate by remember { mutableStateOf(existing?.interviewDate?.ifBlank { BcvRateService.todayIso() } ?: BcvRateService.todayIso()) }
    var decisionReason by remember { mutableStateOf(existing?.decisionReason ?: "") }
    var salaryText by remember { mutableStateOf(existing?.salaryExpectationUsd?.takeIf { it > 0 }?.toString() ?: "") }
    var notes by remember { mutableStateOf(existing?.interviewNotes ?: "") }

    // Evaluaciones técnicas, exámenes médicos y prueba física de uniforme
    var techScoreText by remember { mutableStateOf(existing?.technicalTestScore?.takeIf { it > 0 }?.toString() ?: "") }
    var techNotes by remember { mutableStateOf(existing?.technicalTestNotes ?: "") }
    var medicalStatus by remember { mutableStateOf(existing?.medicalExamStatus?.ifBlank { "PENDIENTE" } ?: "PENDIENTE") }
    var medicalNotes by remember { mutableStateOf(existing?.medicalExamNotes ?: "") }
    var declShirt by remember { mutableStateOf(existing?.declaredShirtSize?.ifBlank { "M" } ?: "M") }
    var declPants by remember { mutableStateOf(existing?.declaredPantsSize?.ifBlank { "32" } ?: "32") }
    var declBoot by remember { mutableStateOf(existing?.declaredBootSize?.ifBlank { "40" } ?: "40") }
    var fitShirt by remember { mutableStateOf(existing?.fittedShirtSize ?: "") }
    var fitPants by remember { mutableStateOf(existing?.fittedPantsSize ?: "") }
    var fitBoot by remember { mutableStateOf(existing?.fittedBootSize ?: "") }
    var uniformCondition by remember {
        mutableStateOf(
            when (existing?.uniformCondition?.trim()?.uppercase(Locale.ROOT)) {
                "USADO", "UM24" -> "USADO"
                else -> "NUEVO"
            }
        )
    }

    val distancePreview = remember(address, targetWorkCenter, clients) {
        if (address.isBlank()) null
        else {
            val candPt = GeoDistanceHelper.resolveCoordinates(address = address, name = fullName)
            val matched = clients.firstOrNull { it.name.equals(targetWorkCenter, ignoreCase = true) }
            val destPt = if (matched != null) {
                GeoDistanceHelper.resolveCoordinates(matched.latitude, matched.longitude, matched.mapsUrl, matched.address, matched.name)
            } else null
            if (destPt != null && candPt.hasValidCoords() && destPt.hasValidCoords()) {
                val route = GeoDistanceHelper.calculateRoute(candPt, destPt)
                "Distancia a ${matched?.name ?: "Destino"}: ${route.distanceKm} km (~${route.estimatedMinutes} min)"
            } else null
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Registrar Postulante y Pruebas" else "Ficha de Selección y Pruebas") },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(value = fullName, onValueChange = { fullName = it }, label = { Text("Nombre Completo *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = cedula, onValueChange = { cedula = it }, label = { Text("Cédula") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = phone, onValueChange = { phone = it }, label = { Text("Teléfono") }, singleLine = true, modifier = Modifier.weight(1f))
                }
                OutlinedTextField(value = address, onValueChange = { address = it }, label = { Text("Dirección de residencia") }, maxLines = 2, modifier = Modifier.fillMaxWidth())
                if (clients.isNotEmpty()) {
                    Box {
                        OutlinedButton(onClick = { showClientMenu = true }, modifier = Modifier.fillMaxWidth()) {
                            Text(targetWorkCenter.ifBlank { "Estructura / Servicio destino" }, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = null)
                        }
                        DropdownMenu(expanded = showClientMenu, onDismissRequest = { showClientMenu = false }) {
                            clients.forEach { c ->
                                DropdownMenuItem(
                                    text = { Text("${c.name} (${c.address.ifBlank { "Sin dir." }})") },
                                    onClick = { targetWorkCenter = c.name; showClientMenu = false }
                                )
                            }
                        }
                    }
                }
                if (distancePreview != null) {
                    Surface(shape = RoundedCornerShape(8.dp), color = kalpeColors.slateContainer.copy(alpha = 0.6f), modifier = Modifier.fillMaxWidth()) {
                        Text(distancePreview, style = MaterialTheme.typography.labelSmall, color = kalpeColors.slate, modifier = Modifier.padding(8.dp))
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = targetRole, onValueChange = { targetRole = it }, label = { Text("Cargo *") }, singleLine = true, modifier = Modifier.weight(1.2f))
                    OutlinedTextField(value = interviewDate, onValueChange = { interviewDate = it }, label = { Text("Fecha (YYYY-MM-DD)") }, singleLine = true, modifier = Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = targetWorkCenter, onValueChange = { targetWorkCenter = it }, label = { Text("Estructura") }, singleLine = true, modifier = Modifier.weight(1.2f))
                    OutlinedTextField(value = salaryText, onValueChange = { salaryText = it }, label = { Text("Aspiración USD") }, singleLine = true, modifier = Modifier.weight(1f))
                }
                OutlinedTextField(value = email, onValueChange = { email = it }, label = { Text("Correo") }, singleLine = true, modifier = Modifier.fillMaxWidth())

                HorizontalDivider()
                Text("Evaluación Técnica y Examen Médico", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = kalpeColors.navy)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = techScoreText, onValueChange = { techScoreText = it.filter(Char::isDigit) }, label = { Text("Prueba Técnica (0-100)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.weight(0.9f))
                    OutlinedTextField(value = techNotes, onValueChange = { techNotes = it }, label = { Text("Conocimientos / Maquinaria") }, singleLine = true, modifier = Modifier.weight(1.3f))
                }
                Text("Examen Médico Pre-empleo:", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("PENDIENTE", "APTO", "OBSERVACION", "NO_APTO").forEach { m ->
                        FilterChip(selected = medicalStatus == m, onClick = { medicalStatus = m }, label = { Text(m) })
                    }
                }
                OutlinedTextField(value = medicalNotes, onValueChange = { medicalNotes = it }, label = { Text("Detalle evaluación médica") }, singleLine = true, modifier = Modifier.fillMaxWidth())

                HorizontalDivider()
                Text("Prueba Física de Uniforme (Tallas Declaradas vs Reales)", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = kalpeColors.navy)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(value = declShirt, onValueChange = { declShirt = it }, label = { Text("Camisa declarada") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = declPants, onValueChange = { declPants = it }, label = { Text("Pantalón declarado") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = declBoot, onValueChange = { declBoot = it }, label = { Text("Bota declarada") }, singleLine = true, modifier = Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(value = fitShirt, onValueChange = { fitShirt = it }, label = { Text("Camisa real") }, placeholder = { Text(declShirt) }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = fitPants, onValueChange = { fitPants = it }, label = { Text("Pantalón real") }, placeholder = { Text(declPants) }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = fitBoot, onValueChange = { fitBoot = it }, label = { Text("Bota real") }, placeholder = { Text(declBoot) }, singleLine = true, modifier = Modifier.weight(1f))
                }
                Text("Condición del uniforme probado:", style = MaterialTheme.typography.labelMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = uniformCondition == "NUEVO", onClick = { uniformCondition = "NUEVO" }, label = { Text("Uniforme Nuevo") })
                    FilterChip(selected = uniformCondition == "USADO", onClick = { uniformCondition = "USADO" }, label = { Text("Uniforme Usado") })
                }

                HorizontalDivider()
                Text("Etapa / Decisión:", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    CandidateStage.entries.forEach { st ->
                        FilterChip(selected = stage == st, onClick = { stage = st }, label = { Text(st.label) })
                    }
                }
                OutlinedTextField(value = decisionReason, onValueChange = { decisionReason = it }, label = { Text("Motivo de selección / descarte") }, maxLines = 2, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("Observaciones de la entrevista") }, minLines = 2, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val sal = salaryText.replace(',', '.').toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
                    onSave(
                        CandidateDialogInput(
                            existingId = existing?.id,
                            fullName = fullName,
                            cedula = cedula,
                            phone = phone,
                            email = email,
                            targetRole = targetRole,
                            targetWorkCenter = targetWorkCenter,
                            stage = stage,
                            interviewNotes = notes,
                            salaryExpectationUsd = sal,
                            address = address,
                            decisionReason = decisionReason,
                            interviewDate = interviewDate,
                            technicalTestScore = (techScoreText.toIntOrNull() ?: 0).coerceIn(0, 100),
                            technicalTestNotes = techNotes,
                            medicalExamStatus = medicalStatus,
                            medicalExamNotes = medicalNotes,
                            declaredShirtSize = declShirt,
                            declaredPantsSize = declPants,
                            declaredBootSize = declBoot,
                            fittedShirtSize = fitShirt,
                            fittedPantsSize = fitPants,
                            fittedBootSize = fitBoot,
                            uniformCondition = uniformCondition,
                            uniformRequestedToWarehouse = existing?.uniformRequestedToWarehouse ?: false
                        )
                    )
                },
                enabled = fullName.trim().length >= 2 && targetRole.trim().length >= 2,
                modifier = Modifier.testTag("candidate_save_button")
            ) { Text("Archivar") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ReceptionLogEditorDialog(
    existing: ReceptionLogEntry?,
    onDismiss: () -> Unit,
    onSave: (ReceptionDialogInput) -> Unit
) {
    val nowTime = remember { SimpleDateFormat("HH:mm", Locale.US).format(Date()) }
    var logDate by remember { mutableStateOf(existing?.logDate?.ifBlank { BcvRateService.todayIso() } ?: BcvRateService.todayIso()) }
    var logTime by remember { mutableStateOf(existing?.entryTime?.ifBlank { nowTime } ?: nowTime) }
    var entryType by remember { mutableStateOf(existing?.typeEnum() ?: ReceptionLogType.VISITANTE) }
    var direction by remember { mutableStateOf(existing?.directionEnum() ?: ReceptionLogDirection.SEDE) }
    var linkedModule by remember { mutableStateOf(existing?.linkedModule ?: "") }
    var documentRef by remember { mutableStateOf(existing?.documentRef ?: "") }
    var validated by remember { mutableStateOf(existing?.validated ?: false) }
    var personName by remember { mutableStateOf(existing?.personName ?: "") }
    var organization by remember { mutableStateOf(existing?.organization ?: "") }
    var phone by remember { mutableStateOf(existing?.phone ?: "") }
    var targetDepartment by remember { mutableStateOf(existing?.targetPerson ?: "Administración / Gerencia") }
    var subject by remember { mutableStateOf(existing?.subject ?: "") }
    var status by remember { mutableStateOf(existing?.statusEnum() ?: ReceptionStatus.EN_ESPERA) }
    var handledBy by remember { mutableStateOf(existing?.recordedBy ?: "Recepción") }
    var notes by remember { mutableStateOf(existing?.notes ?: "") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Nuevo Registro de Recepción" else "Editar Control de Recepción") },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Flujo (Entrada / Salida / Sede):", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ReceptionLogDirection.entries.forEach { d ->
                        FilterChip(selected = direction == d, onClick = { direction = d }, label = { Text(d.label) })
                    }
                }
                Text("Tipo de atención:", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    ReceptionLogType.entries.forEach { t ->
                        FilterChip(selected = entryType == t, onClick = { entryType = t }, label = { Text(t.label) })
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = logDate, onValueChange = { logDate = it }, label = { Text("Fecha YYYY-MM-DD") }, singleLine = true, modifier = Modifier.weight(1.2f))
                    OutlinedTextField(value = logTime, onValueChange = { logTime = it }, label = { Text("Hora") }, singleLine = true, modifier = Modifier.weight(0.8f))
                }
                OutlinedTextField(value = personName, onValueChange = { personName = it }, label = { Text("Persona / Chofer / Mensajero *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = organization, onValueChange = { organization = it }, label = { Text("Empresa / Proveedor") }, singleLine = true, modifier = Modifier.weight(1.2f))
                    OutlinedTextField(value = phone, onValueChange = { phone = it }, label = { Text("Teléfono") }, singleLine = true, modifier = Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = targetDepartment, onValueChange = { targetDepartment = it }, label = { Text("Dirigido a") }, singleLine = true, modifier = Modifier.weight(1.1f))
                    OutlinedTextField(value = documentRef, onValueChange = { documentRef = it }, label = { Text("Ref. Doc / Nota") }, singleLine = true, modifier = Modifier.weight(0.9f))
                }
                OutlinedTextField(value = subject, onValueChange = { subject = it }, label = { Text("Asunto / Detalle de carga / Recado *") }, maxLines = 2, modifier = Modifier.fillMaxWidth())
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = validated, onCheckedChange = { validated = it })
                        Text("Verificado físicamente en Recepción / Vigilancia", style = MaterialTheme.typography.bodySmall)
                    }
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ReceptionStatus.entries.forEach { st ->
                        FilterChip(selected = status == st, onClick = { status = st }, label = { Text(st.label) })
                    }
                }
                OutlinedTextField(value = handledBy, onValueChange = { handledBy = it }, label = { Text("Atendido por (Recepcionista)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("Notas adicionales") }, maxLines = 2, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(
                        ReceptionDialogInput(
                            existingId = existing?.id,
                            logDate = logDate.trim(),
                            logTime = logTime.trim(),
                            entryType = entryType,
                            direction = direction,
                            linkedModule = linkedModule,
                            documentRef = documentRef.trim(),
                            validated = validated,
                            personName = personName,
                            organization = organization,
                            phone = phone,
                            targetDepartment = targetDepartment,
                            subject = subject,
                            status = status,
                            handledBy = handledBy,
                            notes = notes
                        )
                    )
                },
                enabled = personName.trim().length >= 2 && subject.trim().length >= 2,
                modifier = Modifier.testTag("reception_save_button")
            ) { Text("Guardar") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}
