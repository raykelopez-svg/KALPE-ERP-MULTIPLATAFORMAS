package com.kalpe.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.LocalShipping
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.Navigation
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Route
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.UTurnLeft
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kalpe.app.data.model.ClientSite
import com.kalpe.app.data.model.Company
import com.kalpe.app.data.model.DeliveryNote
import com.kalpe.app.data.model.SpecialService
import com.kalpe.app.data.model.Supplier
import com.kalpe.app.data.model.TransportRouteStop
import com.kalpe.app.data.model.TransportStopStatus
import com.kalpe.app.data.model.TransportTrip
import com.kalpe.app.data.model.TransportTripStatus
import com.kalpe.app.data.model.Worker
import com.kalpe.app.data.model.WorkerLoan
import com.kalpe.app.data.model.WorkerStatus
import com.kalpe.app.data.util.GeoDistanceHelper
import com.kalpe.app.data.util.SearchUtils
import com.kalpe.app.ui.components.ErpElevatedCard
import com.kalpe.app.ui.components.ErpEmptyState
import com.kalpe.app.ui.components.ErpLocationSelectorCard
import com.kalpe.app.ui.components.ErpMetadataBox
import com.kalpe.app.ui.components.ErpSelectorTrigger
import com.kalpe.app.ui.components.ErpStatusPill
import com.kalpe.app.ui.components.InteractiveRouteWebMap
import com.kalpe.app.ui.components.KpiCard
import com.kalpe.app.ui.components.MapRoutePin
import com.kalpe.app.ui.theme.AmberContainer
import com.kalpe.app.ui.theme.AmberTertiary
import com.kalpe.app.ui.theme.CrimsonContainer
import com.kalpe.app.ui.theme.CrimsonDanger
import com.kalpe.app.ui.theme.CyanContainer
import com.kalpe.app.ui.theme.CyanSecondary
import com.kalpe.app.ui.theme.EmeraldContainer
import com.kalpe.app.ui.theme.EmeraldSuccess
import androidx.compose.ui.text.TextStyle
import com.kalpe.app.ui.theme.JetBrainsMonoFont
import com.kalpe.app.ui.theme.NavyContainer
import com.kalpe.app.ui.theme.NavyPrimary
import com.kalpe.app.viewmodel.ErpWorkspaceSnapshot
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.UUID

private val MonoStyle = TextStyle(fontFamily = JetBrainsMonoFont)

private enum class DestinationSourceMode(val label: String) {
    CLIENT("Cliente"),
    SUPPLIER("Proveedor"),
    SPECIAL("Servicio Especial"),
    CUSTOM("Mapa / Manual")
}

private data class TransportTripSubmit(
    val existingId: String?,
    val tripCode: String,
    val driverName: String,
    val vehicleName: String,
    val vehiclePlate: String,
    val originName: String,
    val originAddress: String,
    val originLat: Double,
    val originLng: Double,
    val destinationName: String,
    val destinationAddress: String,
    val destinationMapsUrl: String,
    val destinationLat: Double,
    val destinationLng: Double,
    val purpose: String,
    val tripDate: String,
    val departureTime: String,
    val arrivalTime: String,
    val returnTime: String,
    val distanceKm: Double,
    val estimatedMinutes: Int,
    val status: TransportTripStatus,
    val notes: String,
    val linkedDocumentRef: String = "",
    val linkedDeliveryNoteIds: List<String> = emptyList(),
    val stops: List<TransportRouteStop> = emptyList(),
    val activeStopId: String = "",
    val odometerStartKm: Double = 0.0,
    val odometerEndKm: Double = 0.0,
    val fuelCostUsd: Double = 0.0,
    val tollCostUsd: Double = 0.0,
    val cancelReason: String = "",
    val earlyReturnReason: String = "",
    val requestNonce: String = ""
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TransportMapsScreen(
    snapshot: ErpWorkspaceSnapshot,
    onSaveTrip: (
        existingId: String?,
        companyId: String,
        tripCode: String,
        driverName: String,
        vehicleName: String,
        vehiclePlate: String,
        originName: String,
        originAddress: String,
        originLat: Double,
        originLng: Double,
        destinationName: String,
        destinationAddress: String,
        destinationMapsUrl: String,
        destinationLat: Double,
        destinationLng: Double,
        purpose: String,
        tripDate: String,
        departureTime: String,
        arrivalTime: String,
        returnTime: String,
        distanceKm: Double,
        estimatedMinutes: Int,
        status: TransportTripStatus,
        notes: String,
        linkedDocumentRef: String,
        linkedDeliveryNoteIds: List<String>,
        stops: List<TransportRouteStop>,
        activeStopId: String,
        odometerStartKm: Double,
        odometerEndKm: Double,
        fuelCostUsd: Double,
        tollCostUsd: Double,
        cancelReason: String,
        earlyReturnReason: String,
        requestNonce: String
    ) -> Unit,
    onDeleteTrip: (String) -> Unit,
    onNotify: (String) -> Unit,
    onOpenDeliveryNotePdf: ((DeliveryNote) -> Unit)? = null
) {
    val context = LocalContext.current
    val company = snapshot.activeCompany
    val trips = snapshot.transportTrips

    var statusFilter by remember { mutableStateOf<TransportTripStatus?>(null) }
    var searchQuery by remember { mutableStateOf("") }
    var selectedTripIdForMap by remember { mutableStateOf<String?>(null) }
    var showTripDialog by remember { mutableStateOf(false) }
    var editingTrip by remember { mutableStateOf<TransportTrip?>(null) }

    // Reason dialogs for Cancel / Skip Stop / Early Return
    var cancelTargetTrip by remember { mutableStateOf<TransportTrip?>(null) }
    var skipTargetPair by remember { mutableStateOf<Pair<TransportTrip, TransportRouteStop>?>(null) }
    var earlyReturnTrip by remember { mutableStateOf<TransportTrip?>(null) }
    var chooseNextStopTrip by remember { mutableStateOf<TransportTrip?>(null) }

    fun nowTimeStr(): String = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
    fun todayDateStr(): String = SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()).format(Date())
    val nowMinutes = remember(trips.size) {
        Calendar.getInstance().let { it.get(Calendar.HOUR_OF_DAY) * 60 + it.get(Calendar.MINUTE) }
    }

    fun dispatchTripSave(trip: TransportTrip, newStatus: TransportTripStatus, stops: List<TransportRouteStop>, activeStopId: String, dep: String = trip.departureTime, arr: String = trip.arrivalTime, ret: String = trip.returnTime, cancelReason: String = trip.cancelReason, earlyReason: String = trip.earlyReturnReason) {
        if (company == null) return
        val effectiveActive = stops.firstOrNull { it.stopId == activeStopId } ?: stops.firstOrNull()
        val km = if (trip.distanceKm > 0.0) trip.distanceKm else {
            val orig = GeoDistanceHelper.resolveCoordinates(trip.originLat, trip.originLng, "", trip.originAddress, trip.originName)
            var sum = 0.0
            var prev = orig
            stops.forEach { s ->
                val pt = GeoDistanceHelper.resolveCoordinates(s.latitude, s.longitude, s.mapsUrl, s.address, s.destinationName)
                sum += GeoDistanceHelper.calculateRoute(prev, pt).distanceKm
                prev = pt
            }
            sum
        }
        onSaveTrip(
            trip.id, company.id, trip.tripCode, trip.driverName, trip.vehicleName, trip.vehiclePlate,
            trip.originName, trip.originAddress, trip.originLat, trip.originLng,
            effectiveActive?.destinationName ?: trip.destinationName,
            effectiveActive?.address ?: trip.destinationAddress,
            effectiveActive?.mapsUrl ?: trip.destinationMapsUrl,
            effectiveActive?.latitude ?: trip.destinationLat,
            effectiveActive?.longitude ?: trip.destinationLng,
            trip.purpose, trip.tripDate.ifBlank { todayDateStr() }, dep, arr, ret,
            km, trip.estimatedMinutes, newStatus, trip.notes,
            trip.linkedDocumentRef, trip.effectiveLinkedNoteIds(),
            stops, activeStopId,
            trip.odometerStartKm, trip.odometerEndKm, trip.fuelCostUsd, trip.tollCostUsd,
            cancelReason, earlyReason, trip.requestNonce
        )
    }

    val filteredTrips = remember(trips, statusFilter, searchQuery) {
        trips.filter { trip ->
            val matchesStatus = statusFilter == null || trip.statusEnum() == statusFilter
            val stopText = trip.parsedStops().joinToString(" ") { "${it.destinationName} ${it.address} ${it.linkedDeliveryNoteCode}" }
            val matchesQuery = SearchUtils.matchesNormalized(
                searchQuery,
                trip.tripCode,
                trip.driverName,
                trip.vehicleName,
                trip.vehiclePlate,
                trip.destinationName,
                trip.destinationAddress,
                trip.purpose,
                trip.linkedDocumentRef,
                stopText
            )
            matchesStatus && matchesQuery
        }
    }
    val selectedTripForMap = remember(trips, filteredTrips, selectedTripIdForMap) {
        trips.firstOrNull { it.id == selectedTripIdForMap } ?: filteredTrips.firstOrNull() ?: trips.firstOrNull()
    }
    val activeCount = trips.count { it.statusEnum().occupiesResources() }
    val pendingDispatchCount = trips.count { it.statusEnum() == TransportTripStatus.PROGRAMADO }
    val totalKm = trips.sumOf { it.distanceKm }

    Scaffold(
        floatingActionButton = {
            if (company != null) {
                FloatingActionButton(
                    onClick = {
                        editingTrip = null
                        showTripDialog = true
                    },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.testTag("transport_add_trip_fab")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = "Programar salida de transporte")
                }
            }
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .testTag("transport_maps_screen"),
            contentPadding = PaddingValues(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Column {
                    Text(
                        text = "Transporte y Rutas Multi-Parada",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "${company?.shortName ?: "Empresa"} • Candado 1:1 por Nota de Entrega, exclusividad chofer/placa y mapa interactivo OSM",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            item {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    KpiCard(
                        title = "En Ruta / Activos",
                        value = activeCount.toString(),
                        subtitle = "$pendingDispatchCount por salir",
                        icon = Icons.Rounded.DirectionsCar,
                        accentColor = CyanSecondary,
                        modifier = Modifier.weight(1f)
                    )
                    KpiCard(
                        title = "Distancia Acumulada",
                        value = "%.1f km".format(totalKm),
                        subtitle = "${trips.size} viajes totales",
                        icon = Icons.Rounded.Route,
                        accentColor = EmeraldSuccess,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // Real Interactive Leaflet + OSM Multi-Stop Route Map
            item {
                val activeTrip = selectedTripForMap ?: filteredTrips.firstOrNull()
                InteractiveRouteMapCard(
                    company = company,
                    trip = activeTrip,
                    onOpenGoogleMaps = { trip ->
                        val stops = trip.parsedStops()
                        val orderedWaypoints = stops.filter { it.statusEnum() != TransportStopStatus.OMITIDA }
                            .ifEmpty { stops }
                        val destinationList = orderedWaypoints.map {
                            GeoDistanceHelper.resolveCoordinates(it.latitude, it.longitude, it.mapsUrl, it.address, it.destinationName)
                        }
                        val originPt = GeoDistanceHelper.resolveCoordinates(
                            trip.originLat, trip.originLng, "", trip.originAddress, trip.originName
                        )
                        if (destinationList.size >= 2) {
                            GeoDistanceHelper.openGoogleMapsMultiStopDirections(
                                context = context,
                                origin = originPt,
                                originAddress = trip.originAddress.ifBlank { trip.originName },
                                orderedStops = destinationList,
                                stopAddresses = orderedWaypoints.map { it.address.ifBlank { it.destinationName } }
                            )
                        } else {
                            val single = stops.firstOrNull()
                            GeoDistanceHelper.openGoogleMapsDirections(
                                context = context,
                                originAddress = trip.originAddress.ifBlank { trip.originName },
                                originLat = trip.originLat,
                                originLng = trip.originLng,
                                destAddress = (single?.address ?: trip.destinationAddress).ifBlank { single?.destinationName ?: trip.destinationName },
                                destMapsUrl = single?.mapsUrl ?: trip.destinationMapsUrl,
                                destLat = single?.latitude ?: trip.destinationLat,
                                destLng = single?.longitude ?: trip.destinationLng
                            )
                        }
                    }
                )
            }

            item {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Buscar viaje, Nota de Entrega, chofer, placa, parada o proveedor...") },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    trailingIcon = {
                        if (searchQuery.isNotBlank()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(Icons.Rounded.Close, contentDescription = "Limpiar búsqueda")
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().testTag("transport_search_input")
                )
            }

            item {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Surface(
                        onClick = { statusFilter = null },
                        shape = RoundedCornerShape(20.dp),
                        color = if (statusFilter == null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, if (statusFilter == null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Row(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                "Todos (${trips.size})",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (statusFilter == null) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                    TransportTripStatus.entries.forEach { st ->
                        val count = trips.count { it.statusEnum() == st }
                        val sel = statusFilter == st
                        Surface(
                            onClick = { statusFilter = if (sel) null else st },
                            shape = RoundedCornerShape(20.dp),
                            color = if (sel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, if (sel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Row(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    "${st.label} ($count)",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (sel) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
            }

            if (filteredTrips.isEmpty()) {
                item {
                    ErpEmptyState(
                        icon = Icons.Rounded.DirectionsCar,
                        title = "Sin despachos registrados",
                        subtitle = "Pulsa + para programar una salida (1 o varias paradas), vincular Notas de Entrega con candado 1:1 y seguir la ruta en el mapa."
                    )
                }
            } else {
                items(filteredTrips, key = { it.id }) { trip ->
                    val isSelected = selectedTripForMap?.id == trip.id
                    val linkedNotes = remember(trip, snapshot.deliveryNotes) {
                        val ids = trip.effectiveLinkedNoteIds().toSet()
                        snapshot.deliveryNotes.filter { it.id in ids }
                    }
                    TransportTripCard(
                        trip = trip,
                        linkedNotes = linkedNotes,
                        selectedOnMap = isSelected,
                        isDelayed = trip.isRouteDelayed(nowMinutes),
                        onSelectForMap = { selectedTripIdForMap = trip.id },
                        onStartDeparture = {
                            if (trip.driverName.isBlank() || trip.driverName.equals("Chofer por asignar", true)) {
                                onNotify("Asigna un chofer real editando el viaje antes de salir.")
                                editingTrip = trip
                                showTripDialog = true
                            } else {
                                val stops = trip.parsedStops().mapIndexed { idx, s ->
                                    if (idx == 0 && s.statusEnum() == TransportStopStatus.PENDIENTE) {
                                        s.copy(status = TransportStopStatus.EN_CURSO.code)
                                    } else s
                                }
                                val firstId = stops.firstOrNull { it.statusEnum() == TransportStopStatus.EN_CURSO }?.stopId
                                    ?: stops.firstOrNull()?.stopId.orEmpty()
                                dispatchTripSave(
                                    trip = trip,
                                    newStatus = TransportTripStatus.EN_RUTA,
                                    stops = stops,
                                    activeStopId = firstId,
                                    dep = trip.departureTime.ifBlank { nowTimeStr() }
                                )
                            }
                        },
                        onArriveActiveStop = { stop ->
                            val now = nowTimeStr()
                            val updatedStops = trip.parsedStops().map {
                                if (it.stopId == stop.stopId) {
                                    it.copy(status = TransportStopStatus.LLEGADO.code, arrivalTime = now)
                                } else it
                            }
                            val remaining = updatedStops.filter { !it.statusEnum().isTerminal() }
                            dispatchTripSave(
                                trip = trip,
                                newStatus = TransportTripStatus.LLEGO,
                                stops = updatedStops,
                                activeStopId = remaining.firstOrNull()?.stopId ?: stop.stopId,
                                arr = trip.arrivalTime.ifBlank { now }
                            )
                        },
                        onPickNextStop = { chooseNextStopTrip = trip },
                        onSkipStop = { stop -> skipTargetPair = trip to stop },
                        onStartReturn = {
                            val pending = trip.pendingStops()
                            if (pending.isNotEmpty()) {
                                earlyReturnTrip = trip
                            } else {
                                dispatchTripSave(
                                    trip = trip,
                                    newStatus = TransportTripStatus.RETORNANDO,
                                    stops = trip.parsedStops(),
                                    activeStopId = trip.activeStopId
                                )
                            }
                        },
                        onCompleteReturn = {
                            dispatchTripSave(
                                trip = trip,
                                newStatus = TransportTripStatus.COMPLETADO,
                                stops = trip.parsedStops(),
                                activeStopId = trip.activeStopId,
                                ret = nowTimeStr()
                            )
                        },
                        onCancelTrip = { cancelTargetTrip = trip },
                        onOpenMaps = {
                            val stops = trip.parsedStops().filter { it.statusEnum() != TransportStopStatus.OMITIDA }
                            val originPt = GeoDistanceHelper.resolveCoordinates(trip.originLat, trip.originLng, "", trip.originAddress, trip.originName)
                            if (stops.size >= 2) {
                                val resolved = stops.map {
                                    GeoDistanceHelper.resolveCoordinates(it.latitude, it.longitude, it.mapsUrl, it.address, it.destinationName)
                                }
                                GeoDistanceHelper.openGoogleMapsMultiStopDirections(
                                    context = context,
                                    origin = originPt,
                                    originAddress = trip.originAddress.ifBlank { trip.originName },
                                    orderedStops = resolved,
                                    stopAddresses = stops.map { it.address.ifBlank { it.destinationName } }
                                )
                            } else {
                                val single = stops.firstOrNull()
                                GeoDistanceHelper.openGoogleMapsDirections(
                                    context = context,
                                    originAddress = trip.originAddress.ifBlank { trip.originName },
                                    originLat = trip.originLat,
                                    originLng = trip.originLng,
                                    destAddress = (single?.address ?: trip.destinationAddress).ifBlank { single?.destinationName ?: trip.destinationName },
                                    destMapsUrl = single?.mapsUrl ?: trip.destinationMapsUrl,
                                    destLat = single?.latitude ?: trip.destinationLat,
                                    destLng = single?.longitude ?: trip.destinationLng
                                )
                            }
                        },
                        onOpenNotePdf = onOpenDeliveryNotePdf,
                        onEdit = {
                            editingTrip = trip
                            showTripDialog = true
                        },
                        onDelete = { onDeleteTrip(trip.id) }
                    )
                }
            }
            item { Spacer(Modifier.height(76.dp)) }
        }
    }

    // Choose next pending stop dialog (dynamic route reordering)
    chooseNextStopTrip?.let { trip ->
        val pending = trip.pendingStops()
        AlertDialog(
            onDismissRequest = { chooseNextStopTrip = null },
            title = { Text("Elegir Siguiente Parada • ${trip.tripCode}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Selecciona a qué parada se dirige ahora el chofer:", style = MaterialTheme.typography.bodySmall)
                    pending.forEach { stop ->
                        Surface(
                            onClick = {
                                val updated = trip.parsedStops().map { s ->
                                    when {
                                        s.stopId == stop.stopId -> s.copy(status = TransportStopStatus.EN_CURSO.code)
                                        s.statusEnum() == TransportStopStatus.EN_CURSO -> s.copy(status = TransportStopStatus.PENDIENTE.code)
                                        else -> s
                                    }
                                }
                                dispatchTripSave(
                                    trip = trip,
                                    newStatus = TransportTripStatus.EN_RUTA,
                                    stops = updated,
                                    activeStopId = stop.stopId
                                )
                                chooseNextStopTrip = null
                            },
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, NavyPrimary.copy(alpha = 0.4f)),
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                        ) {
                            Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.Navigation, contentDescription = null, tint = NavyPrimary, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Column(Modifier.weight(1f)) {
                                    Text("${stop.order}. ${stop.destinationName}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                    if (stop.linkedDeliveryNoteCode.isNotBlank()) {
                                        Text("Nota: ${stop.linkedDeliveryNoteCode}", style = MonoStyle, color = CyanSecondary)
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { chooseNextStopTrip = null }) { Text("Cerrar") }
            }
        )
    }

    // Cancel trip dialog (releases 1:1 DeliveryNote locks to REPROGRAMAR)
    cancelTargetTrip?.let { trip ->
        var reason by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { cancelTargetTrip = null },
            title = { Text("Cancelar Viaje ${trip.tripCode}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Al cancelar se liberarán todas las Notas de Entrega vinculadas (estado REPROGRAMAR) y quedarán disponibles chofer y vehículo.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedTextField(
                        value = reason,
                        onValueChange = { reason = it },
                        label = { Text("Motivo de cancelación *") },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = reason.trim().length >= 3,
                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonDanger),
                    onClick = {
                        dispatchTripSave(
                            trip = trip,
                            newStatus = TransportTripStatus.CANCELADO,
                            stops = trip.parsedStops().map {
                                if (!it.statusEnum().isTerminal()) it.copy(status = TransportStopStatus.OMITIDA.code, skipReason = reason.trim())
                                else it
                            },
                            activeStopId = "",
                            cancelReason = reason.trim()
                        )
                        cancelTargetTrip = null
                    }
                ) { Text("Confirmar Cancelación") }
            },
            dismissButton = { TextButton(onClick = { cancelTargetTrip = null }) { Text("Volver") } }
        )
    }

    // Skip single stop dialog
    skipTargetPair?.let { (trip, stop) ->
        var reason by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { skipTargetPair = null },
            title = { Text("Omitir Parada ${stop.order}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Omitir \"${stop.destinationName}\"" +
                            if (stop.linkedDeliveryNoteCode.isNotBlank()) " liberará la nota ${stop.linkedDeliveryNoteCode} a REPROGRAMAR." else ".",
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedTextField(
                        value = reason,
                        onValueChange = { reason = it },
                        label = { Text("Motivo de omisión *") },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = reason.trim().length >= 3,
                    colors = ButtonDefaults.buttonColors(containerColor = AmberTertiary),
                    onClick = {
                        val updated = trip.parsedStops().map {
                            if (it.stopId == stop.stopId) it.copy(status = TransportStopStatus.OMITIDA.code, skipReason = reason.trim())
                            else it
                        }
                        val nextActive = updated.firstOrNull { !it.statusEnum().isTerminal() }?.stopId.orEmpty()
                        dispatchTripSave(
                            trip = trip,
                            newStatus = trip.statusEnum(),
                            stops = updated,
                            activeStopId = nextActive
                        )
                        skipTargetPair = null
                    }
                ) { Text("Omitir y Liberar") }
            },
            dismissButton = { TextButton(onClick = { skipTargetPair = null }) { Text("Cancelar") } }
        )
    }

    // Early return dialog when pending stops still exist
    earlyReturnTrip?.let { trip ->
        var reason by remember { mutableStateOf("") }
        val pendingCount = trip.pendingStops().size
        AlertDialog(
            onDismissRequest = { earlyReturnTrip = null },
            title = { Text("Retorno Anticipado a Sede") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Aún quedan $pendingCount parada(s) pendiente(s). Si retornas ahora, esas paradas se marcarán como OMITIDA y sus Notas de Entrega quedarán en REPROGRAMAR.",
                        style = MaterialTheme.typography.bodySmall,
                        color = AmberTertiary
                    )
                    OutlinedTextField(
                        value = reason,
                        onValueChange = { reason = it },
                        label = { Text("Motivo del retorno anticipado *") },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = reason.trim().length >= 3,
                    colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary),
                    onClick = {
                        val updated = trip.parsedStops().map {
                            if (!it.statusEnum().isTerminal()) it.copy(status = TransportStopStatus.OMITIDA.code, skipReason = "Retorno anticipado: ${reason.trim()}")
                            else it
                        }
                        dispatchTripSave(
                            trip = trip,
                            newStatus = TransportTripStatus.RETORNANDO,
                            stops = updated,
                            activeStopId = "",
                            earlyReason = reason.trim()
                        )
                        earlyReturnTrip = null
                    }
                ) { Text("Iniciar Retorno") }
            },
            dismissButton = { TextButton(onClick = { earlyReturnTrip = null }) { Text("Cancelar") } }
        )
    }

    if (showTripDialog && company != null) {
        TransportTripDialog(
            company = company,
            companies = snapshot.companies,
            existing = editingTrip,
            existingCount = trips.size,
            workers = snapshot.workers,
            allWorkers = snapshot.allWorkers,
            workerLoans = snapshot.workerLoans,
            allTransportTrips = snapshot.allTransportTrips,
            clients = snapshot.clients,
            suppliers = snapshot.suppliers,
            specialServices = snapshot.specialServices,
            deliveryNotes = snapshot.deliveryNotes,
            onDismiss = { showTripDialog = false },
            onSave = { sub ->
                onSaveTrip(
                    sub.existingId, company.id, sub.tripCode, sub.driverName, sub.vehicleName, sub.vehiclePlate,
                    sub.originName, sub.originAddress, sub.originLat, sub.originLng,
                    sub.destinationName, sub.destinationAddress, sub.destinationMapsUrl, sub.destinationLat, sub.destinationLng,
                    sub.purpose, sub.tripDate, sub.departureTime, sub.arrivalTime, sub.returnTime,
                    sub.distanceKm, sub.estimatedMinutes, sub.status, sub.notes,
                    sub.linkedDocumentRef, sub.linkedDeliveryNoteIds, sub.stops, sub.activeStopId,
                    sub.odometerStartKm, sub.odometerEndKm, sub.fuelCostUsd, sub.tollCostUsd,
                    sub.cancelReason, sub.earlyReturnReason, sub.requestNonce
                )
                showTripDialog = false
            }
        )
    }
}

@Composable
private fun InteractiveRouteMapCard(
    company: Company?,
    trip: TransportTrip?,
    onOpenGoogleMaps: (TransportTrip) -> Unit
) {
    val originPt = remember(trip, company) {
        if (trip != null) {
            GeoDistanceHelper.resolveCoordinates(trip.originLat, trip.originLng, "", trip.originAddress, trip.originName)
        } else {
            GeoDistanceHelper.resolveCoordinates(
                explicitLat = company?.latitude ?: 0.0,
                explicitLng = company?.longitude ?: 0.0,
                mapsUrl = company?.mapsUrl.orEmpty(),
                address = company?.fiscalAddress.orEmpty(),
                name = company?.warehouseName ?: "Sede Principal"
            )
        }
    }
    val stops = remember(trip) { trip?.parsedStops().orEmpty() }
    val pins = remember(originPt, stops) {
        val list = mutableListOf(
            MapRoutePin(
                label = "Sede: ${originPt.label}",
                latitude = originPt.latitude,
                longitude = originPt.longitude,
                role = "ORIGIN",
                orderNumber = 0
            )
        )
        stops.forEach { stop ->
            val pt = GeoDistanceHelper.resolveCoordinates(stop.latitude, stop.longitude, stop.mapsUrl, stop.address, stop.destinationName)
            val role = when (stop.statusEnum()) {
                TransportStopStatus.LLEGADO -> "DONE"
                TransportStopStatus.EN_CURSO -> "ACTIVE"
                TransportStopStatus.OMITIDA -> "SKIPPED"
                TransportStopStatus.PENDIENTE -> "STOP"
            }
            list += MapRoutePin(
                label = "${stop.order}. ${stop.destinationName}",
                latitude = pt.latitude,
                longitude = pt.longitude,
                role = role,
                orderNumber = stop.order
            )
        }
        list
    }

    ErpElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Rounded.Map, contentDescription = null, tint = NavyPrimary, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (trip != null) "Ruta OSM • ${trip.tripCode}" else "Mapa Operativo OSM",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (trip != null && trip.distanceKm > 0.0) {
                    ErpStatusPill(
                        label = if (trip.estimatedMinutes > 0) "${"%.1f".format(trip.distanceKm)} km • ~${trip.estimatedMinutes} min" else "${"%.1f".format(trip.distanceKm)} km",
                        containerColor = CyanContainer,
                        contentColor = CyanSecondary
                    )
                }
            }

            InteractiveRouteWebMap(
                pins = pins,
                height = 240.dp
            )

            if (trip != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${trip.driverName} • ${trip.vehicleName} (${trip.vehiclePlate.ifBlank { "Sin placa" }})",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${stops.size} parada(s) • ${stops.count { it.statusEnum() == TransportStopStatus.LLEGADO }} completada(s)",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = { onOpenGoogleMaps(trip) },
                        modifier = Modifier.heightIn(min = 48.dp).testTag("transport_open_google_maps_hero")
                    ) {
                        Icon(Icons.Rounded.Navigation, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Google Maps")
                    }
                }
            } else {
                Text(
                    text = "Selecciona o registra un despacho para visualizar sus paradas en el mapa y abrir la ruta real en Google Maps.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TransportTripCard(
    trip: TransportTrip,
    linkedNotes: List<DeliveryNote>,
    selectedOnMap: Boolean,
    isDelayed: Boolean,
    onSelectForMap: () -> Unit,
    onStartDeparture: () -> Unit,
    onArriveActiveStop: (TransportRouteStop) -> Unit,
    onPickNextStop: () -> Unit,
    onSkipStop: (TransportRouteStop) -> Unit,
    onStartReturn: () -> Unit,
    onCompleteReturn: () -> Unit,
    onCancelTrip: () -> Unit,
    onOpenMaps: () -> Unit,
    onOpenNotePdf: ((DeliveryNote) -> Unit)?,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val st = trip.statusEnum()
    val (bg, fg) = when (st) {
        TransportTripStatus.PROGRAMADO -> NavyContainer to NavyPrimary
        TransportTripStatus.EN_RUTA -> AmberContainer to AmberTertiary
        TransportTripStatus.LLEGO -> CyanContainer to CyanSecondary
        TransportTripStatus.RETORNANDO -> CyanContainer to NavyPrimary
        TransportTripStatus.COMPLETADO -> EmeraldContainer to EmeraldSuccess
        TransportTripStatus.CANCELADO -> CrimsonContainer to CrimsonDanger
    }
    val stops = remember(trip) { trip.parsedStops() }
    val activeStop = remember(trip) { trip.activeStop() }
    val pendingStops = remember(trip) { trip.pendingStops() }

    ErpElevatedCard(
        accentBorderColor = if (selectedOnMap) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onSelectForMap() }
            .testTag("transport_trip_card_${trip.id}")
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        ErpStatusPill(label = trip.tripCode, containerColor = NavyContainer, contentColor = NavyPrimary)
                        if (trip.distanceKm > 0) {
                            ErpStatusPill(label = "%.1f km".format(trip.distanceKm), containerColor = CyanContainer, contentColor = CyanSecondary)
                        }
                        if (trip.effectiveLinkedNoteIds().isNotEmpty()) {
                            ErpStatusPill(
                                label = "Nota Vinculada (${trip.effectiveLinkedNoteIds().size})",
                                containerColor = EmeraldContainer,
                                contentColor = EmeraldSuccess,
                                icon = Icons.Rounded.Lock
                            )
                        }
                        if (isDelayed) {
                            ErpStatusPill(
                                label = "RETRASO",
                                containerColor = CrimsonContainer,
                                contentColor = CrimsonDanger,
                                icon = Icons.Rounded.WarningAmber
                            )
                        }
                    }
                    Text(
                        text = if (stops.size > 1) "${stops.size} paradas • ${trip.destinationName}" else trip.destinationName,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Chofer: ${trip.driverName} • ${trip.vehicleName} (${trip.vehiclePlate.ifBlank { "Sin placa" }})",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.width(8.dp))
                ErpStatusPill(label = st.label, containerColor = bg, contentColor = fg)
            }

            if (trip.purpose.isNotBlank()) {
                Text(
                    text = "Motivo: ${trip.purpose}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = FontWeight.Medium
                )
            }

            // Stops timeline list
            if (stops.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    stops.forEach { stop ->
                        val sEnum = stop.statusEnum()
                        val (sBg, sFg) = when (sEnum) {
                            TransportStopStatus.LLEGADO -> EmeraldContainer to EmeraldSuccess
                            TransportStopStatus.EN_CURSO -> CyanContainer to CyanSecondary
                            TransportStopStatus.OMITIDA -> CrimsonContainer to CrimsonDanger
                            TransportStopStatus.PENDIENTE -> AmberContainer to AmberTertiary
                        }
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = sBg.copy(alpha = 0.35f),
                            border = BorderStroke(
                                width = if (stop.stopId == activeStop?.stopId && st.occupiesResources()) 1.5.dp else 1.dp,
                                color = if (stop.stopId == activeStop?.stopId && st.occupiesResources()) NavyPrimary else sFg.copy(alpha = 0.3f)
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${stop.order}.",
                                    style = MonoStyle,
                                    fontWeight = FontWeight.Bold,
                                    color = sFg
                                )
                                Spacer(Modifier.width(6.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        text = "${stop.destinationName} (${stop.destinationType})",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    val sub = buildString {
                                        if (stop.linkedDeliveryNoteCode.isNotBlank()) append("Nota: ${stop.linkedDeliveryNoteCode}")
                                        if (stop.arrivalTime.isNotBlank()) {
                                            if (isNotEmpty()) append(" • ")
                                            append("Llegó ${stop.arrivalTime}")
                                        }
                                        if (stop.skipReason.isNotBlank()) {
                                            if (isNotEmpty()) append(" • ")
                                            append("Omitida: ${stop.skipReason}")
                                        }
                                    }
                                    if (sub.isNotBlank()) {
                                        Text(sub, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                                ErpStatusPill(label = sEnum.label, containerColor = sBg, contentColor = sFg)
                                if (st == TransportTripStatus.EN_RUTA || st == TransportTripStatus.LLEGO) {
                                    if (!sEnum.isTerminal()) {
                                        IconButton(onClick = { onSkipStop(stop) }) {
                                            Icon(Icons.Rounded.SkipNext, contentDescription = "Omitir parada", tint = AmberTertiary, modifier = Modifier.size(18.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Linked DeliveryNote PDF quick chip (opens without prices by default via caller)
            if (linkedNotes.isNotEmpty() && onOpenNotePdf != null) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    linkedNotes.forEach { n ->
                        Surface(
                            onClick = { onOpenNotePdf(n) },
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Row(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.ReceiptLong, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimaryContainer, modifier = Modifier.size(14.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Ver ${n.controlNumber} (Sin Precios)", style = MonoStyle, color = MaterialTheme.colorScheme.onPrimaryContainer)
                            }
                        }
                    }
                }
            }

            ErpMetadataBox(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text("Salida", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(trip.departureTime.ifBlank { "--:--" }, style = MonoStyle, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text("Llegada", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(trip.arrivalTime.ifBlank { "--:--" }, style = MonoStyle, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text("Retorno", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(trip.returnTime.ifBlank { "--:--" }, style = MonoStyle, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
                        }
                    }
                    if (trip.odometerStartKm > 0 || trip.odometerEndKm > 0 || trip.fuelCostUsd > 0 || trip.tollCostUsd > 0) {
                        Text(
                            text = "Odómetro: ${trip.odometerStartKm.toInt()}→${trip.odometerEndKm.toInt()} km • Combustible: $${"%.2f".format(trip.fuelCostUsd)} • Peaje: $${"%.2f".format(trip.tollCostUsd)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            if (trip.cancelReason.isNotBlank()) {
                Text("Cancelado: ${trip.cancelReason}", style = MaterialTheme.typography.labelSmall, color = CrimsonDanger)
            }
            if (trip.earlyReturnReason.isNotBlank()) {
                Text("Retorno anticipado: ${trip.earlyReturnReason}", style = MaterialTheme.typography.labelSmall, color = AmberTertiary)
            }

            // Strict sequential state machine action buttons
            when (st) {
                TransportTripStatus.PROGRAMADO -> {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = onStartDeparture,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            ),
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("transport_depart_${trip.id}")
                        ) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Salir a Ruta")
                        }
                        OutlinedButton(
                            onClick = onCancelTrip,
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Icon(Icons.Rounded.Cancel, contentDescription = null, tint = CrimsonDanger, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Cancelar", color = CrimsonDanger)
                        }
                    }
                }
                TransportTripStatus.EN_RUTA -> {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (activeStop != null && !activeStop.statusEnum().isTerminal()) {
                            Button(
                                onClick = { onArriveActiveStop(activeStop) },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.primary,
                                    contentColor = MaterialTheme.colorScheme.onPrimary
                                ),
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("transport_arrived_${trip.id}")
                            ) {
                                Icon(Icons.Rounded.Flag, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Llegué a Parada ${activeStop.order}")
                            }
                        }
                        if (pendingStops.size > 1) {
                            FilledTonalButton(
                                onClick = onPickNextStop,
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Text("Otra Parada")
                            }
                        }
                    }
                }
                TransportTripStatus.LLEGO -> {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (pendingStops.isNotEmpty()) {
                                FilledTonalButton(
                                    onClick = onPickNextStop,
                                    modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                                ) {
                                    Icon(Icons.Rounded.Navigation, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Siguiente (${pendingStops.size})")
                                }
                                OutlinedButton(
                                    onClick = onStartReturn,
                                    modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("transport_start_return_${trip.id}")
                                ) {
                                    Icon(Icons.Rounded.UTurnLeft, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Retorno Anticipado", maxLines = 1)
                                }
                            } else {
                                Button(
                                    onClick = onCompleteReturn,
                                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldSuccess),
                                    modifier = Modifier.weight(1.2f).heightIn(min = 48.dp).testTag("transport_returned_${trip.id}")
                                ) {
                                    Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Registrar Retorno")
                                }
                                OutlinedButton(
                                    onClick = onStartReturn,
                                    modifier = Modifier.heightIn(min = 48.dp).testTag("transport_start_return_${trip.id}")
                                ) {
                                    Icon(Icons.Rounded.UTurnLeft, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("En Retorno")
                                }
                            }
                        }
                    }
                }
                TransportTripStatus.RETORNANDO -> {
                    Button(
                        onClick = onCompleteReturn,
                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldSuccess),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("transport_returned_${trip.id}")
                    ) {
                        Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Confirmar Retorno en Sede")
                    }
                }
                TransportTripStatus.COMPLETADO, TransportTripStatus.CANCELADO -> Unit
            }

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                OutlinedButton(
                    onClick = onOpenMaps,
                    modifier = Modifier.heightIn(min = 48.dp).testTag("transport_maps_${trip.id}")
                ) {
                    Icon(Icons.Rounded.Navigation, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Ruta Maps")
                }
                OutlinedButton(onClick = onEdit, modifier = Modifier.heightIn(min = 48.dp)) {
                    Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Editar")
                }
                if (st == TransportTripStatus.PROGRAMADO || st == TransportTripStatus.COMPLETADO || st == TransportTripStatus.CANCELADO) {
                    IconButton(onClick = onDelete) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Eliminar viaje", tint = CrimsonDanger)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TransportTripDialog(
    company: Company,
    companies: List<Company>,
    existing: TransportTrip?,
    existingCount: Int,
    workers: List<Worker>,
    allWorkers: List<Worker>,
    workerLoans: List<WorkerLoan>,
    allTransportTrips: List<TransportTrip>,
    clients: List<ClientSite>,
    suppliers: List<Supplier>,
    specialServices: List<SpecialService>,
    deliveryNotes: List<DeliveryNote>,
    onDismiss: () -> Unit,
    onSave: (TransportTripSubmit) -> Unit
) {
    val nowTime = remember { SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date()) }
    val todayDate = remember { SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()).format(Date()) }
    val companiesById = remember(companies) { companies.associateBy { it.id } }
    val requestNonce = remember(existing?.id) { existing?.requestNonce?.ifBlank { UUID.randomUUID().toString() } ?: UUID.randomUUID().toString() }

    // Strict driver conflict check in SAME company AND across all sibling companies
    val busyDriversMap = remember(allTransportTrips, existing?.id, companiesById, company.id) {
        allTransportTrips
            .filter { trip -> trip.id != existing?.id && trip.statusEnum().occupiesResources() }
            .associate { trip ->
                val lbl = if (trip.companyId == company.id) "esta empresa (${trip.tripCode})"
                else "${companiesById[trip.companyId]?.shortName ?: "otra empresa"} (${trip.tripCode})"
                trip.driverName.trim().lowercase(Locale.ROOT) to lbl
            }
    }
    val busyPlatesMap = remember(allTransportTrips, existing?.id, companiesById) {
        allTransportTrips
            .filter { trip -> trip.id != existing?.id && trip.statusEnum().occupiesResources() && trip.normalizedPlate().length >= 3 }
            .associate { trip ->
                trip.normalizedPlate() to "${companiesById[trip.companyId]?.shortName ?: "empresa"} (${trip.tripCode})"
            }
    }

    val availableChoferes = remember(company.id, workers, allWorkers, workerLoans, busyDriversMap) {
        val allById = allWorkers.associateBy { it.id }
        val native = workers
            .filter { it.statusEnum() == WorkerStatus.ACTIVO && it.role.contains("CHOFER", ignoreCase = true) }
            .map { it.fullName to "${it.fullName} • Chofer (${company.shortName})" }
        val loaned = workerLoans
            .filter { loan ->
                if (!loan.isCurrentlyActive() || loan.borrowingCompanyId != company.id) return@filter false
                val linkedWorker = allById[loan.workerId]
                val effectiveRole = loan.workerRole.ifBlank { linkedWorker?.role.orEmpty() }
                val isActive = linkedWorker == null || linkedWorker.statusEnum() == WorkerStatus.ACTIVO
                isActive && effectiveRole.contains("CHOFER", ignoreCase = true)
            }
            .map { it.workerName to "${it.workerName} • Chofer (Prestado por ${it.hiringCompanyName})" }
        (native + loaned)
            .distinctBy { it.first.trim().lowercase(Locale.ROOT) }
            .filter { (name, _) -> name.trim().lowercase(Locale.ROOT) !in busyDriversMap }
    }

    // Notes eligible to attach (showing locked ones with lock label)
    val outboundNotes = remember(deliveryNotes) {
        deliveryNotes.filter { !it.voided() && !it.isReturnNote() }
    }

    var tripCode by remember { mutableStateOf(existing?.tripCode ?: "VIAJE-%03d".format(existingCount + 1)) }
    var driverName by remember { mutableStateOf(existing?.driverName ?: "") }
    var showDriverPicker by remember { mutableStateOf(false) }
    var driverSearch by remember { mutableStateOf("") }
    var vehicleName by remember { mutableStateOf(existing?.vehicleName ?: "") }
    var vehiclePlate by remember { mutableStateOf(existing?.vehiclePlate ?: "") }

    var originName by remember { mutableStateOf(existing?.originName ?: company.warehouseName.ifBlank { "Almacén Principal" }) }
    var originAddress by remember { mutableStateOf(existing?.originAddress ?: company.fiscalAddress) }
    var originLat by remember { mutableStateOf(existing?.originLat ?: company.latitude) }
    var originLng by remember { mutableStateOf(existing?.originLng ?: company.longitude) }

    val stopsList = remember {
        mutableStateListOf<TransportRouteStop>().apply {
            addAll(existing?.parsedStops().orEmpty())
        }
    }

    // Add-stop composer state
    var destMode by remember { mutableStateOf(DestinationSourceMode.CLIENT) }
    var stopSearch by remember { mutableStateOf("") }
    var customName by remember { mutableStateOf("") }
    var customAddr by remember { mutableStateOf("") }
    var customUrl by remember { mutableStateOf("") }
    var customLat by remember { mutableStateOf(0.0) }
    var customLng by remember { mutableStateOf(0.0) }
    var selectedNoteIdForStop by remember { mutableStateOf("") }

    var purpose by remember { mutableStateOf(existing?.purpose ?: "Entrega de materiales") }
    var departureTime by remember { mutableStateOf(existing?.departureTime ?: "") }
    var odoStart by remember { mutableStateOf(if ((existing?.odometerStartKm ?: 0.0) > 0) existing!!.odometerStartKm.toString() else "") }
    var odoEnd by remember { mutableStateOf(if ((existing?.odometerEndKm ?: 0.0) > 0) existing!!.odometerEndKm.toString() else "") }
    var fuelCost by remember { mutableStateOf(if ((existing?.fuelCostUsd ?: 0.0) > 0) existing!!.fuelCostUsd.toString() else "") }
    var tollCost by remember { mutableStateOf(if ((existing?.tollCostUsd ?: 0.0) > 0) existing!!.tollCostUsd.toString() else "") }
    var status by remember { mutableStateOf(existing?.statusEnum() ?: TransportTripStatus.PROGRAMADO) }
    var notes by remember { mutableStateOf(existing?.notes ?: "") }

    val manualBusyDriver = busyDriversMap[driverName.trim().lowercase(Locale.ROOT)]
    val normPlate = vehiclePlate.uppercase(Locale.ROOT).replace(Regex("[^A-Z0-9]"), "")
    val manualBusyPlate = if (normPlate.length >= 3 && normPlate != "PORASIGNAR" && normPlate != "SP") busyPlatesMap[normPlate] else null

    val totalMetrics = remember(originName, originAddress, originLat, originLng, stopsList.toList()) {
        val orig = GeoDistanceHelper.resolveCoordinates(originLat, originLng, company.mapsUrl, originAddress, originName)
        var km = 0.0
        var mins = 0
        var prev = orig
        stopsList.forEach { s ->
            val pt = GeoDistanceHelper.resolveCoordinates(s.latitude, s.longitude, s.mapsUrl, s.address, s.destinationName)
            val m = GeoDistanceHelper.calculateRoute(prev, pt)
            km += m.distanceKm
            mins += m.estimatedMinutes
            prev = pt
        }
        km to mins
    }

    val filteredChoferes = remember(availableChoferes, driverSearch) {
        availableChoferes.filter { (name, label) -> SearchUtils.matchesNormalized(driverSearch, name, label) }
    }
    val filteredClients = remember(clients, stopSearch) {
        clients.filter { SearchUtils.matchesNormalized(stopSearch, it.name, it.address, it.contactName) }
    }
    val filteredSuppliers = remember(suppliers, stopSearch) {
        suppliers.filter { SearchUtils.matchesNormalized(stopSearch, it.name, it.rif, it.address, it.corridor) }
    }
    val filteredSpecials = remember(specialServices, stopSearch) {
        specialServices.filter { SearchUtils.matchesNormalized(stopSearch, it.serviceCode, it.clientName, it.siteLocation, it.serviceDescription) }
    }

    fun appendStop(type: String, name: String, addr: String, url: String, lat: Double, lng: Double) {
        if (name.trim().length < 2) return
        val noteObj = outboundNotes.firstOrNull { it.id == selectedNoteIdForStop }
        val isLockedElsewhere = noteObj != null && noteObj.hasActiveDispatch() && noteObj.transportTripId != existing?.id
        val safeNoteId = if (isLockedElsewhere) "" else noteObj?.id.orEmpty()
        val safeNoteCode = if (isLockedElsewhere) "" else noteObj?.controlNumber.orEmpty()
        stopsList.add(
            TransportRouteStop(
                stopId = "stop_${System.currentTimeMillis()}_${stopsList.size + 1}",
                order = stopsList.size + 1,
                destinationType = type,
                destinationName = name.trim(),
                address = addr.trim(),
                mapsUrl = url.trim(),
                latitude = lat,
                longitude = lng,
                linkedDeliveryNoteId = safeNoteId,
                linkedDeliveryNoteCode = safeNoteCode,
                status = TransportStopStatus.PENDIENTE.code
            )
        )
        selectedNoteIdForStop = ""
        customName = ""
        customAddr = ""
        customUrl = ""
        customLat = 0.0
        customLng = 0.0
    }

    val canSave = driverName.trim().length >= 2 &&
        vehicleName.trim().length >= 2 &&
        stopsList.isNotEmpty() &&
        manualBusyDriver == null &&
        manualBusyPlate == null

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Programar Despacho Multi-Parada" else "Editar ${existing.tripCode}") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = tripCode, onValueChange = { tripCode = it }, label = { Text("Código") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = departureTime, onValueChange = { departureTime = it }, label = { Text("Hora Salida") }, placeholder = { Text(nowTime) }, singleLine = true, modifier = Modifier.weight(0.9f))
                }

                // Driver selector (same company + cross company exclusivity)
                OutlinedTextField(
                    value = driverName,
                    onValueChange = { driverName = it },
                    label = { Text("Chofer *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                ErpSelectorTrigger(
                    label = "Chofer disponible",
                    value = if (showDriverPicker) "Ocultar lista (${availableChoferes.size})" else "Elegir chofer (${availableChoferes.size} libres)",
                    leadingIcon = Icons.Rounded.DirectionsCar,
                    onClick = { showDriverPicker = !showDriverPicker },
                    modifier = Modifier.testTag("transport_select_chofer_button")
                )
                if (showDriverPicker) {
                    OutlinedTextField(
                        value = driverSearch,
                        onValueChange = { driverSearch = it },
                        placeholder = { Text("Buscar chofer...") },
                        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Column(
                        modifier = Modifier.fillMaxWidth().heightIn(max = 140.dp).verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        filteredChoferes.forEach { (name, label) ->
                            Surface(
                                onClick = {
                                    driverName = name
                                    showDriverPicker = false
                                },
                                shape = RoundedCornerShape(10.dp),
                                color = if (driverName.equals(name, true)) NavyContainer else MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                            ) {
                                Text(label, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(10.dp))
                            }
                        }
                    }
                }
                if (manualBusyDriver != null) {
                    Surface(shape = RoundedCornerShape(8.dp), color = CrimsonContainer, modifier = Modifier.fillMaxWidth()) {
                        Text(
                            "Candado chofer: ocupado actualmente en $manualBusyDriver.",
                            style = MaterialTheme.typography.labelSmall,
                            color = CrimsonDanger,
                            modifier = Modifier.padding(8.dp)
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = vehicleName, onValueChange = { vehicleName = it }, label = { Text("Vehículo *") }, singleLine = true, modifier = Modifier.weight(1.2f))
                    OutlinedTextField(value = vehiclePlate, onValueChange = { vehiclePlate = it.uppercase() }, label = { Text("Placa") }, singleLine = true, modifier = Modifier.weight(0.9f))
                }
                if (manualBusyPlate != null) {
                    Surface(shape = RoundedCornerShape(8.dp), color = CrimsonContainer, modifier = Modifier.fillMaxWidth()) {
                        Text(
                            "Candado vehículo: placa asignada al viaje activo en $manualBusyPlate.",
                            style = MaterialTheme.typography.labelSmall,
                            color = CrimsonDanger,
                            modifier = Modifier.padding(8.dp)
                        )
                    }
                }

                HorizontalDivider()
                Text("Paradas de la Ruta (${stopsList.size})", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = NavyPrimary)
                if (stopsList.isEmpty()) {
                    Text(
                        "Agrega al menos 1 parada (Cliente, Proveedor, Servicio Especial o Mapa Interactivo).",
                        style = MaterialTheme.typography.bodySmall,
                        color = AmberTertiary
                    )
                } else {
                    stopsList.forEachIndexed { idx, stop ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = NavyContainer.copy(alpha = 0.3f),
                            border = BorderStroke(1.dp, NavyPrimary.copy(alpha = 0.3f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(modifier = Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text("${idx + 1}. ${stop.destinationName}", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                                    Text(
                                        "${stop.destinationType}${if (stop.linkedDeliveryNoteCode.isNotBlank()) " • Nota: ${stop.linkedDeliveryNoteCode}" else ""}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (idx > 0) {
                                    IconButton(onClick = {
                                        val tmp = stopsList[idx - 1]
                                        stopsList[idx - 1] = stop
                                        stopsList[idx] = tmp
                                    }) {
                                        Icon(Icons.Rounded.ArrowUpward, contentDescription = "Subir parada", modifier = Modifier.size(18.dp))
                                    }
                                }
                                if (idx < stopsList.lastIndex) {
                                    IconButton(onClick = {
                                        val tmp = stopsList[idx + 1]
                                        stopsList[idx + 1] = stop
                                        stopsList[idx] = tmp
                                    }) {
                                        Icon(Icons.Rounded.ArrowDownward, contentDescription = "Bajar parada", modifier = Modifier.size(18.dp))
                                    }
                                }
                                IconButton(onClick = { stopsList.removeAt(idx) }) {
                                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Quitar parada", tint = CrimsonDanger, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                    Text(
                        text = "Ruta estimada total: ${"%.1f".format(totalMetrics.first)} km • ~${totalMetrics.second} min",
                        style = MonoStyle,
                        color = CyanSecondary
                    )
                }

                // Optional DeliveryNote 1:1 attachment before adding stop
                if (outboundNotes.isNotEmpty()) {
                    Text("Vincular Nota de Entrega (Candado 1:1 opcional)", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        outboundNotes.take(10).forEach { n ->
                            val lockedByOther = n.hasActiveDispatch() && n.transportTripId != existing?.id
                            val alreadyInDraft = stopsList.any { it.linkedDeliveryNoteId == n.id }
                            val disabled = lockedByOther || alreadyInDraft
                            val selected = selectedNoteIdForStop == n.id
                            Surface(
                                onClick = {
                                    if (!disabled) selectedNoteIdForStop = if (selected) "" else n.id
                                },
                                shape = RoundedCornerShape(10.dp),
                                color = when {
                                    disabled -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                                    selected -> EmeraldContainer
                                    else -> MaterialTheme.colorScheme.surface
                                },
                                border = BorderStroke(1.dp, if (selected) EmeraldSuccess else MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Row(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                    if (lockedByOther) {
                                        Icon(Icons.Rounded.Lock, contentDescription = "Nota bloqueada", modifier = Modifier.size(14.dp), tint = CrimsonDanger)
                                        Spacer(Modifier.width(4.dp))
                                    }
                                    Text(
                                        text = if (lockedByOther) "${n.controlNumber} (${n.transportTripCode})" else n.controlNumber,
                                        style = MonoStyle,
                                        color = if (disabled) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                    }
                }

                // Destination source tabs to add a stop
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    DestinationSourceMode.entries.forEach { m ->
                        val sel = destMode == m
                        Surface(
                            onClick = { destMode = m },
                            shape = RoundedCornerShape(16.dp),
                            color = if (sel) NavyPrimary else MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, if (sel) NavyPrimary else MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Row(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(m.label, style = MaterialTheme.typography.labelMedium, color = if (sel) Color.White else MaterialTheme.colorScheme.onSurface)
                            }
                        }
                    }
                }

                when (destMode) {
                    DestinationSourceMode.CLIENT, DestinationSourceMode.SUPPLIER, DestinationSourceMode.SPECIAL -> {
                        OutlinedTextField(
                            value = stopSearch,
                            onValueChange = { stopSearch = it },
                            placeholder = { Text("Buscar ${destMode.label.lowercase()}...") },
                            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Column(
                            modifier = Modifier.fillMaxWidth().heightIn(max = 150.dp).verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            when (destMode) {
                                DestinationSourceMode.CLIENT -> filteredClients.forEach { c ->
                                    Surface(
                                        onClick = { appendStop("CLIENTE", c.name, c.address, c.mapsUrl, c.latitude, c.longitude) },
                                        shape = RoundedCornerShape(10.dp),
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                                    ) {
                                        Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                            Icon(Icons.Rounded.Add, contentDescription = "Agregar", tint = NavyPrimary, modifier = Modifier.size(18.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Column {
                                                Text(c.name, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                                                Text(c.address.ifBlank { "Sin dirección" }, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            }
                                        }
                                    }
                                }
                                DestinationSourceMode.SUPPLIER -> filteredSuppliers.forEach { s ->
                                    Surface(
                                        onClick = { appendStop("PROVEEDOR", s.name, s.address, s.mapsUrl, s.latitude, s.longitude) },
                                        shape = RoundedCornerShape(10.dp),
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                                    ) {
                                        Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                            Icon(Icons.Rounded.Add, contentDescription = "Agregar", tint = NavyPrimary, modifier = Modifier.size(18.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Column {
                                                Text(s.name, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                                                Text(s.address.ifBlank { s.corridor.ifBlank { "Sin dirección" } }, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            }
                                        }
                                    }
                                }
                                DestinationSourceMode.SPECIAL -> filteredSpecials.forEach { sp ->
                                    Surface(
                                        onClick = { appendStop("SERVICIO_ESPECIAL", "${sp.serviceCode} • ${sp.clientName}", sp.siteLocation, sp.siteMapsUrl, sp.siteLatitude, sp.siteLongitude) },
                                        shape = RoundedCornerShape(10.dp),
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                                    ) {
                                        Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                            Icon(Icons.Rounded.Add, contentDescription = "Agregar", tint = NavyPrimary, modifier = Modifier.size(18.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Column {
                                                Text("${sp.serviceCode} — ${sp.clientName}", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                                                Text(sp.siteLocation.ifBlank { sp.serviceDescription }, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            }
                                        }
                                    }
                                }
                                else -> Unit
                            }
                        }
                    }
                    DestinationSourceMode.CUSTOM -> {
                        OutlinedTextField(value = customName, onValueChange = { customName = it }, label = { Text("Nombre del destino") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        ErpLocationSelectorCard(
                            entityName = customName.ifBlank { "Ubicación GPS de la Parada" },
                            address = customAddr,
                            mapsUrl = customUrl,
                            latitude = customLat,
                            longitude = customLng,
                            onUpdateLocation = { addr, url, lat, lng ->
                                if (addr != null) customAddr = addr
                                customUrl = url
                                customLat = lat
                                customLng = lng
                            }
                        )
                        FilledTonalButton(
                            enabled = customName.trim().length >= 2,
                            onClick = { appendStop("OTRO", customName, customAddr, customUrl, customLat, customLng) },
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Agregar Parada a la Ruta")
                        }
                    }
                }

                HorizontalDivider()
                OutlinedTextField(value = purpose, onValueChange = { purpose = it }, label = { Text("Propósito / Carga") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = odoStart, onValueChange = { odoStart = it }, label = { Text("Odómetro Inicial") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = odoEnd, onValueChange = { odoEnd = it }, label = { Text("Odómetro Final") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = fuelCost, onValueChange = { fuelCost = it }, label = { Text("Combustible USD") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = tollCost, onValueChange = { tollCost = it }, label = { Text("Peajes USD") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.weight(1f))
                }
                OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("Observaciones") }, minLines = 2, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            Button(
                enabled = canSave,
                onClick = {
                    val orderedStops = stopsList.mapIndexed { i, s -> s.copy(order = i + 1) }
                    val first = orderedStops.first()
                    val noteIds = orderedStops.map { it.linkedDeliveryNoteId }.filter { it.isNotBlank() }.distinct()
                    val docRef = orderedStops.map { it.linkedDeliveryNoteCode }.filter { it.isNotBlank() }.joinToString(", ")
                    onSave(
                        TransportTripSubmit(
                            existingId = existing?.id,
                            tripCode = tripCode,
                            driverName = driverName,
                            vehicleName = vehicleName,
                            vehiclePlate = vehiclePlate,
                            originName = originName,
                            originAddress = originAddress,
                            originLat = originLat,
                            originLng = originLng,
                            destinationName = first.destinationName,
                            destinationAddress = first.address,
                            destinationMapsUrl = first.mapsUrl,
                            destinationLat = first.latitude,
                            destinationLng = first.longitude,
                            purpose = purpose,
                            tripDate = existing?.tripDate?.ifBlank { todayDate } ?: todayDate,
                            departureTime = departureTime,
                            arrivalTime = existing?.arrivalTime.orEmpty(),
                            returnTime = existing?.returnTime.orEmpty(),
                            distanceKm = totalMetrics.first,
                            estimatedMinutes = totalMetrics.second,
                            status = status,
                            notes = notes,
                            linkedDocumentRef = docRef,
                            linkedDeliveryNoteIds = noteIds,
                            stops = orderedStops,
                            activeStopId = existing?.activeStopId?.ifBlank { first.stopId } ?: first.stopId,
                            odometerStartKm = odoStart.replace(",", ".").toDoubleOrNull() ?: 0.0,
                            odometerEndKm = odoEnd.replace(",", ".").toDoubleOrNull() ?: 0.0,
                            fuelCostUsd = fuelCost.replace(",", ".").toDoubleOrNull() ?: 0.0,
                            tollCostUsd = tollCost.replace(",", ".").toDoubleOrNull() ?: 0.0,
                            cancelReason = existing?.cancelReason.orEmpty(),
                            earlyReturnReason = existing?.earlyReturnReason.orEmpty(),
                            requestNonce = requestNonce
                        )
                    )
                },
                modifier = Modifier.heightIn(min = 48.dp).testTag("transport_save_trip_button")
            ) {
                Icon(Icons.Rounded.LocalShipping, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(if (existing == null) "Programar" else "Guardar")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) { Text("Cancelar") }
        }
    )
}
