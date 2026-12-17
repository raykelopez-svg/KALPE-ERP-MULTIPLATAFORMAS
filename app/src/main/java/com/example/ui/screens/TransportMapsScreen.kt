package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.Navigation
import androidx.compose.material.icons.rounded.Route
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.ClientSite
import com.example.data.model.Company
import com.example.data.model.Supplier
import com.example.data.model.TransportTrip
import com.example.data.model.TransportTripStatus
import com.example.data.model.Worker
import com.example.data.model.WorkerLoan
import com.example.data.model.WorkerStatus
import com.example.data.util.GeoDistanceHelper
import com.example.data.util.RouteMetrics
import com.example.ui.components.ErpEmptyState
import com.example.ui.components.KpiCard
import com.example.ui.components.StatusPill
import com.example.ui.theme.AmberContainer
import com.example.ui.theme.AmberTertiary
import com.example.ui.theme.CrimsonContainer
import com.example.ui.theme.CrimsonDanger
import com.example.ui.theme.CyanContainer
import com.example.ui.theme.CyanSecondary
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.NavyContainer
import com.example.ui.theme.NavyPrimary
import com.example.viewmodel.ErpWorkspaceSnapshot
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class DestinationSourceMode(val label: String) {
    CLIENT("Cliente / Estructura"),
    SUPPLIER("Proveedor"),
    CUSTOM("Nueva Dirección")
}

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
        notes: String
    ) -> Unit,
    onDeleteTrip: (String) -> Unit,
    onNotify: (String) -> Unit
) {
    val context = LocalContext.current
    val company = snapshot.activeCompany
    val trips = snapshot.transportTrips

    var statusFilter by remember { mutableStateOf<TransportTripStatus?>(null) }
    var selectedTripForMap by remember(trips) { mutableStateOf(trips.firstOrNull()) }
    var showTripDialog by remember { mutableStateOf(false) }
    var editingTrip by remember { mutableStateOf<TransportTrip?>(null) }

    val filteredTrips = remember(trips, statusFilter) {
        trips.filter { statusFilter == null || it.statusEnum() == statusFilter }
    }
    val activeCount = trips.count { it.statusEnum() == TransportTripStatus.EN_RUTA || it.statusEnum() == TransportTripStatus.LLEGO }
    val totalKm = trips.sumOf { it.distanceKm }

    fun nowTimeStr(): String = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
    fun todayDateStr(): String = SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()).format(Date())

    Scaffold(
        floatingActionButton = {
            if (company != null) {
                FloatingActionButton(
                    onClick = {
                        editingTrip = null
                        showTripDialog = true
                    },
                    containerColor = NavyPrimary,
                    contentColor = Color.White,
                    modifier = Modifier.testTag("transport_add_trip_fab")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = "Registrar salida de transporte")
                }
            }
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .testTag("transport_maps_screen"),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Column {
                    Text(
                        text = "Transporte, Choferes y Rutas Google Maps",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "${company?.shortName ?: "Empresa"} • Control de salidas, vehículos, tiempos estimados y navegación GPS",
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
                        subtitle = "${trips.size} viajes totales",
                        icon = Icons.Rounded.DirectionsCar,
                        accentColor = CyanSecondary,
                        modifier = Modifier.weight(1f)
                    )
                    KpiCard(
                        title = "Distancia Acumulada",
                        value = "%.1f km".format(totalKm),
                        subtitle = "Cálculo vial estimado",
                        icon = Icons.Rounded.Route,
                        accentColor = EmeraldSuccess,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // Interactive Visual Route Map Card
            item {
                val activeTrip = selectedTripForMap ?: filteredTrips.firstOrNull()
                InteractiveRouteMapCard(
                    company = company,
                    trip = activeTrip,
                    onOpenGoogleMaps = { trip ->
                        GeoDistanceHelper.openGoogleMapsDirections(
                            context = context,
                            originAddress = trip.originAddress.ifBlank { trip.originName },
                            originLat = trip.originLat,
                            originLng = trip.originLng,
                            destAddress = trip.destinationAddress.ifBlank { trip.destinationName },
                            destMapsUrl = trip.destinationMapsUrl,
                            destLat = trip.destinationLat,
                            destLng = trip.destinationLng
                        )
                    }
                )
            }

            item {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    FilterChip(
                        selected = statusFilter == null,
                        onClick = { statusFilter = null },
                        label = { Text("Todos (${trips.size})") }
                    )
                    TransportTripStatus.entries.forEach { st ->
                        FilterChip(
                            selected = statusFilter == st,
                            onClick = { statusFilter = if (statusFilter == st) null else st },
                            label = { Text(st.label) }
                        )
                    }
                }
            }

            if (filteredTrips.isEmpty()) {
                item {
                    ErpEmptyState(
                        icon = Icons.Rounded.DirectionsCar,
                        title = "Sin salidas registradas",
                        subtitle = "Pulsa + para registrar la salida de un chofer, vehículo, destino (cliente/proveedor o dirección nueva) y abrir la ruta en Google Maps."
                    )
                }
            } else {
                items(filteredTrips, key = { it.id }) { trip ->
                    val isSelected = selectedTripForMap?.id == trip.id
                    TransportTripCard(
                        trip = trip,
                        selectedOnMap = isSelected,
                        onSelectForMap = { selectedTripForMap = trip },
                        onMarkArrived = {
                            if (company != null) {
                                val metrics = GeoDistanceHelper.calculateRoute(
                                    GeoDistanceHelper.resolveCoordinates(trip.originLat, trip.originLng, "", trip.originAddress, trip.originName),
                                    GeoDistanceHelper.resolveCoordinates(trip.destinationLat, trip.destinationLng, trip.destinationMapsUrl, trip.destinationAddress, trip.destinationName)
                                )
                                onSaveTrip(
                                    trip.id, company.id, trip.tripCode, trip.driverName, trip.vehicleName, trip.vehiclePlate,
                                    trip.originName, trip.originAddress, trip.originLat, trip.originLng,
                                    trip.destinationName, trip.destinationAddress, trip.destinationMapsUrl, trip.destinationLat, trip.destinationLng,
                                    trip.purpose, todayDateStr(), trip.departureTime, nowTimeStr(), trip.returnTime,
                                    if (trip.distanceKm > 0) trip.distanceKm else metrics.distanceKm,
                                    metrics.estimatedMinutes,
                                    TransportTripStatus.LLEGO,
                                    trip.notes
                                )
                            }
                        },
                        onMarkReturned = {
                            if (company != null) {
                                val metrics = GeoDistanceHelper.calculateRoute(
                                    GeoDistanceHelper.resolveCoordinates(trip.originLat, trip.originLng, "", trip.originAddress, trip.originName),
                                    GeoDistanceHelper.resolveCoordinates(trip.destinationLat, trip.destinationLng, trip.destinationMapsUrl, trip.destinationAddress, trip.destinationName)
                                )
                                onSaveTrip(
                                    trip.id, company.id, trip.tripCode, trip.driverName, trip.vehicleName, trip.vehiclePlate,
                                    trip.originName, trip.originAddress, trip.originLat, trip.originLng,
                                    trip.destinationName, trip.destinationAddress, trip.destinationMapsUrl, trip.destinationLat, trip.destinationLng,
                                    trip.purpose, todayDateStr(), trip.departureTime, trip.arrivalTime.ifBlank { nowTimeStr() }, nowTimeStr(),
                                    if (trip.distanceKm > 0) trip.distanceKm else metrics.distanceKm,
                                    metrics.estimatedMinutes,
                                    TransportTripStatus.COMPLETADO,
                                    trip.notes
                                )
                            }
                        },
                        onOpenMaps = {
                            GeoDistanceHelper.openGoogleMapsDirections(
                                context = context,
                                originAddress = trip.originAddress.ifBlank { trip.originName },
                                originLat = trip.originLat,
                                originLng = trip.originLng,
                                destAddress = trip.destinationAddress.ifBlank { trip.destinationName },
                                destMapsUrl = trip.destinationMapsUrl,
                                destLat = trip.destinationLat,
                                destLng = trip.destinationLng
                            )
                        },
                        onEdit = {
                            editingTrip = trip
                            showTripDialog = true
                        },
                        onDelete = { onDeleteTrip(trip.id) }
                    )
                }
            }
            item { Spacer(Modifier.height(72.dp)) }
        }
    }

    if (showTripDialog && company != null) {
        TransportTripDialog(
            company = company,
            existing = editingTrip,
            existingCount = trips.size,
            workers = snapshot.workers,
            allWorkers = snapshot.allWorkers,
            workerLoans = snapshot.workerLoans,
            clients = snapshot.clients,
            suppliers = snapshot.suppliers,
            onDismiss = { showTripDialog = false },
            onSave = { id, code, driver, vehicle, plate, origName, origAddr, origLat, origLng, destName, destAddr, destUrl, destLat, destLng, purpose, date, depTime, arrTime, retTime, km, mins, status, notes ->
                onSaveTrip(
                    id, company.id, code, driver, vehicle, plate,
                    origName, origAddr, origLat, origLng,
                    destName, destAddr, destUrl, destLat, destLng,
                    purpose, date, depTime, arrTime, retTime, km, mins, status, notes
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
            GeoDistanceHelper.resolveCoordinates(0.0, 0.0, "", company?.fiscalAddress.orEmpty(), company?.warehouseName ?: "Sede Principal")
        }
    }
    val destPt = remember(trip) {
        if (trip != null) {
            GeoDistanceHelper.resolveCoordinates(trip.destinationLat, trip.destinationLng, trip.destinationMapsUrl, trip.destinationAddress, trip.destinationName)
        } else null
    }
    val metrics: RouteMetrics? = remember(originPt, destPt) {
        destPt?.let { GeoDistanceHelper.calculateRoute(originPt, it) }
    }

    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Map, contentDescription = null, tint = NavyPrimary, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (trip != null) "Mapa de Ruta • ${trip.tripCode}" else "Mapa Operativo de Rutas",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                }
                if (metrics != null) {
                    StatusPill(
                        label = "${"%.1f".format(trip?.distanceKm?.takeIf { it > 0 } ?: metrics.distanceKm)} km • ~${metrics.estimatedMinutes} min",
                        containerColor = CyanContainer,
                        contentColor = CyanSecondary
                    )
                }
            }

            // Vector route visualization canvas
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(155.dp)
                    .background(Color(0xFFEFF4FA), RoundedCornerShape(14.dp))
                    .padding(12.dp)
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val gridColor = Color(0xFFD5E1EE)
                    val cols = 6
                    val rows = 4
                    for (i in 1 until cols) {
                        val x = size.width * i / cols
                        drawLine(gridColor, Offset(x, 0f), Offset(x, size.height), strokeWidth = 1f)
                    }
                    for (j in 1 until rows) {
                        val y = size.height * j / rows
                        drawLine(gridColor, Offset(0f, y), Offset(size.width, y), strokeWidth = 1f)
                    }

                    val start = Offset(size.width * 0.14f, size.height * 0.68f)
                    val end = Offset(size.width * 0.86f, size.height * 0.28f)
                    val ctrl = Offset(size.width * 0.48f, size.height * 0.12f)

                    if (destPt != null) {
                        val path = Path().apply {
                            moveTo(start.x, start.y)
                            quadraticTo(ctrl.x, ctrl.y, end.x, end.y)
                        }
                        drawPath(
                            path = path,
                            color = Color(0xFF0E7490).copy(alpha = 0.22f),
                            style = Stroke(width = 14f, cap = StrokeCap.Round)
                        )
                        drawPath(
                            path = path,
                            color = Color(0xFF0F2C59),
                            style = Stroke(
                                width = 5f,
                                cap = StrokeCap.Round,
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 10f))
                            )
                        )
                        // Destination pin
                        drawCircle(Color(0xFF059669).copy(alpha = 0.22f), radius = 20f, center = end)
                        drawCircle(Color(0xFF059669), radius = 10f, center = end)
                        drawCircle(Color.White, radius = 4f, center = end)
                    }
                    // Origin pin
                    drawCircle(Color(0xFF0F2C59).copy(alpha = 0.22f), radius = 20f, center = start)
                    drawCircle(Color(0xFF0F2C59), radius = 10f, center = start)
                    drawCircle(Color.White, radius = 4f, center = start)
                }

                // Origin & Destination labels overlaid cleanly
                Column(modifier = Modifier.align(Alignment.BottomStart)) {
                    Surface(color = NavyPrimary, shape = RoundedCornerShape(6.dp)) {
                        Text(
                            text = "ORIGEN: ${originPt.label.take(26)}",
                            color = Color.White,
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
                if (destPt != null) {
                    Column(modifier = Modifier.align(Alignment.TopEnd), horizontalAlignment = Alignment.End) {
                        Surface(color = EmeraldSuccess, shape = RoundedCornerShape(6.dp)) {
                            Text(
                                text = "DESTINO: ${destPt.label.take(26)}",
                                color = Color.White,
                                style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                }
            }

            if (trip != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${trip.driverName} • ${trip.vehicleName} (${trip.vehiclePlate.ifBlank { "S/P" }})",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = trip.destinationAddress.ifBlank { trip.destinationName },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = { onOpenGoogleMaps(trip) },
                        modifier = Modifier.testTag("transport_open_google_maps_hero")
                    ) {
                        Icon(Icons.Rounded.Navigation, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Google Maps")
                    }
                }
            } else {
                Text(
                    text = "Selecciona o registra un viaje para visualizar su ruta, distancia estimada y abrir navegación en Google Maps.",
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
    selectedOnMap: Boolean,
    onSelectForMap: () -> Unit,
    onMarkArrived: () -> Unit,
    onMarkReturned: () -> Unit,
    onOpenMaps: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val st = trip.statusEnum()
    val (bg, fg) = when (st) {
        TransportTripStatus.EN_RUTA -> AmberContainer to AmberTertiary
        TransportTripStatus.LLEGO -> CyanContainer to CyanSecondary
        TransportTripStatus.COMPLETADO -> EmeraldContainer to EmeraldSuccess
        TransportTripStatus.CANCELADO -> CrimsonContainer to CrimsonDanger
    }

    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = if (selectedOnMap) 2.dp else 1.dp,
            color = if (selectedOnMap) NavyPrimary else MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
        ),
        tonalElevation = if (selectedOnMap) 2.dp else 1.dp,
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
                        StatusPill(label = trip.tripCode, containerColor = NavyContainer, contentColor = NavyPrimary)
                        if (trip.distanceKm > 0) {
                            StatusPill(label = "%.1f km".format(trip.distanceKm), containerColor = CyanContainer, contentColor = CyanSecondary)
                        }
                    }
                    Text(
                        text = trip.destinationName,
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
                StatusPill(label = st.label, containerColor = bg, contentColor = fg)
            }

            if (trip.destinationAddress.isNotBlank()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.LocationOn, contentDescription = null, tint = EmeraldSuccess, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(trip.destinationAddress, style = MaterialTheme.typography.bodySmall)
                }
            }
            if (trip.purpose.isNotBlank()) {
                Text(
                    text = "Motivo: ${trip.purpose}",
                    style = MaterialTheme.typography.labelMedium,
                    color = NavyPrimary
                )
            }

            // Departure / Arrival / Return timestamps
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Schedule, contentDescription = null, modifier = Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.width(4.dp))
                        Text("Salida: ${trip.departureTime.ifBlank { "--:--" }}", style = MaterialTheme.typography.labelSmall)
                    }
                    Text("Llegada: ${trip.arrivalTime.ifBlank { "--:--" }}", style = MaterialTheme.typography.labelSmall)
                    Text("Retorno: ${trip.returnTime.ifBlank { "--:--" }}", style = MaterialTheme.typography.labelSmall)
                }
            }

            // Quick status progression buttons
            if (st == TransportTripStatus.EN_RUTA || st == TransportTripStatus.LLEGO) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (st == TransportTripStatus.EN_RUTA) {
                        FilledTonalButton(
                            onClick = onMarkArrived,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("transport_arrived_${trip.id}")
                        ) {
                            Icon(Icons.Rounded.Flag, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Marcar Llegada")
                        }
                    }
                    Button(
                        onClick = onMarkReturned,
                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldSuccess),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("transport_returned_${trip.id}")
                    ) {
                        Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Marcar Retorno")
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = onOpenMaps,
                    modifier = Modifier.testTag("transport_maps_${trip.id}")
                ) {
                    Icon(Icons.Rounded.Navigation, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Ruta Maps")
                }
                OutlinedButton(onClick = onEdit) {
                    Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Editar")
                }
                Spacer(Modifier.weight(1f))
                IconButton(onClick = onDelete) {
                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Eliminar viaje", tint = CrimsonDanger)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TransportTripDialog(
    company: Company,
    existing: TransportTrip?,
    existingCount: Int,
    workers: List<Worker>,
    allWorkers: List<Worker>,
    workerLoans: List<WorkerLoan>,
    clients: List<ClientSite>,
    suppliers: List<Supplier>,
    onDismiss: () -> Unit,
    onSave: (
        String?, String, String, String, String,
        String, String, Double, Double,
        String, String, String, Double, Double,
        String, String, String, String, String,
        Double, Int, TransportTripStatus, String
    ) -> Unit
) {
    val nowTime = remember { SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date()) }
    val todayDate = remember { SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()).format(Date()) }

    val availableChoferes = remember(company.id, workers, allWorkers, workerLoans) {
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
        (native + loaned).distinctBy { it.first.lowercase(Locale.ROOT) }
    }

    var tripCode by remember { mutableStateOf(existing?.tripCode ?: "VIAJE-%03d".format(existingCount + 1)) }
    var driverName by remember { mutableStateOf(existing?.driverName ?: "") }
    var driverMenuExpanded by remember { mutableStateOf(false) }
    var vehicleName by remember { mutableStateOf(existing?.vehicleName ?: "") }
    var vehiclePlate by remember { mutableStateOf(existing?.vehiclePlate ?: "") }

    var originName by remember { mutableStateOf(existing?.originName ?: company.warehouseName.ifBlank { "Almacén Principal" }) }
    var originAddress by remember { mutableStateOf(existing?.originAddress ?: company.fiscalAddress.ifBlank { "La Urbina, Caracas" }) }

    var destMode by remember { mutableStateOf(if (existing == null && clients.isNotEmpty()) DestinationSourceMode.CLIENT else DestinationSourceMode.CUSTOM) }
    var clientMenuExpanded by remember { mutableStateOf(false) }
    var supplierMenuExpanded by remember { mutableStateOf(false) }

    var destinationName by remember { mutableStateOf(existing?.destinationName ?: "") }
    var destinationAddress by remember { mutableStateOf(existing?.destinationAddress ?: "") }
    var destinationMapsUrl by remember { mutableStateOf(existing?.destinationMapsUrl ?: "") }
    var destLat by remember { mutableStateOf(existing?.destinationLat ?: 0.0) }
    var destLng by remember { mutableStateOf(existing?.destinationLng ?: 0.0) }

    var purpose by remember { mutableStateOf(existing?.purpose ?: "Entrega de materiales") }
    var departureTime by remember { mutableStateOf(existing?.departureTime ?: nowTime) }
    var arrivalTime by remember { mutableStateOf(existing?.arrivalTime ?: "") }
    var returnTime by remember { mutableStateOf(existing?.returnTime ?: "") }
    var status by remember { mutableStateOf(existing?.statusEnum() ?: TransportTripStatus.EN_RUTA) }
    var notes by remember { mutableStateOf(existing?.notes ?: "") }

    val originPt = remember(originName, originAddress) {
        GeoDistanceHelper.resolveCoordinates(0.0, 0.0, "", originAddress, originName)
    }
    val destPt = remember(destinationName, destinationAddress, destinationMapsUrl, destLat, destLng) {
        GeoDistanceHelper.resolveCoordinates(destLat, destLng, destinationMapsUrl, destinationAddress, destinationName)
    }
    val liveRoute = remember(originPt, destPt, destinationName, destinationAddress) {
        if (destinationName.isNotBlank() || destinationAddress.isNotBlank()) {
            GeoDistanceHelper.calculateRoute(originPt, destPt)
        } else null
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Registrar Salida de Transporte" else "Editar ${existing.tripCode}") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = tripCode, onValueChange = { tripCode = it }, label = { Text("Código") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = departureTime, onValueChange = { departureTime = it }, label = { Text("Hora Salida") }, singleLine = true, modifier = Modifier.weight(0.9f))
                }

                // Driver selector strictly filtered to active Choferes (native + loaned)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = driverName,
                        onValueChange = { driverName = it },
                        label = { Text("Chofer *") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Box {
                        OutlinedButton(
                            onClick = { driverMenuExpanded = true },
                            modifier = Modifier.testTag("transport_select_chofer_button")
                        ) {
                            Text("Choferes (${availableChoferes.size})")
                        }
                        DropdownMenu(expanded = driverMenuExpanded, onDismissRequest = { driverMenuExpanded = false }) {
                            if (availableChoferes.isEmpty()) {
                                DropdownMenuItem(
                                    text = { Text("Sin trabajadores activos con cargo CHOFER (propios o en préstamo)") },
                                    onClick = { driverMenuExpanded = false }
                                )
                            } else {
                                availableChoferes.take(30).forEach { (name, label) ->
                                    DropdownMenuItem(
                                        text = { Text(label) },
                                        onClick = {
                                            driverName = name
                                            driverMenuExpanded = false
                                        }
                                    )
                                }
                            }
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = vehicleName, onValueChange = { vehicleName = it }, label = { Text("Vehículo *") }, placeholder = { Text("Ej: Camión NPR / Hilux") }, singleLine = true, modifier = Modifier.weight(1.2f))
                    OutlinedTextField(value = vehiclePlate, onValueChange = { vehiclePlate = it }, label = { Text("Placa") }, singleLine = true, modifier = Modifier.weight(0.8f))
                }

                OutlinedTextField(value = originName, onValueChange = { originName = it }, label = { Text("Origen") }, singleLine = true, modifier = Modifier.fillMaxWidth())

                Text("¿A dónde se dirige?", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    DestinationSourceMode.entries.forEach { m ->
                        FilterChip(
                            selected = destMode == m,
                            onClick = { destMode = m },
                            label = { Text(m.label) }
                        )
                    }
                }

                when (destMode) {
                    DestinationSourceMode.CLIENT -> {
                        Box(modifier = Modifier.fillMaxWidth()) {
                            OutlinedButton(onClick = { clientMenuExpanded = true }, modifier = Modifier.fillMaxWidth()) {
                                Text(destinationName.ifBlank { "Seleccionar Cliente / Estructura (${clients.size})" })
                            }
                            DropdownMenu(expanded = clientMenuExpanded, onDismissRequest = { clientMenuExpanded = false }) {
                                clients.forEach { c ->
                                    DropdownMenuItem(
                                        text = {
                                            Column {
                                                Text(c.name, fontWeight = FontWeight.SemiBold)
                                                Text(c.address.ifBlank { "Sin dirección registrada" }, style = MaterialTheme.typography.labelSmall)
                                            }
                                        },
                                        onClick = {
                                            destinationName = c.name
                                            destinationAddress = c.address
                                            destinationMapsUrl = c.mapsUrl
                                            destLat = c.latitude
                                            destLng = c.longitude
                                            clientMenuExpanded = false
                                        }
                                    )
                                }
                            }
                        }
                    }
                    DestinationSourceMode.SUPPLIER -> {
                        Box(modifier = Modifier.fillMaxWidth()) {
                            OutlinedButton(onClick = { supplierMenuExpanded = true }, modifier = Modifier.fillMaxWidth()) {
                                Text(destinationName.ifBlank { "Seleccionar Proveedor (${suppliers.size})" })
                            }
                            DropdownMenu(expanded = supplierMenuExpanded, onDismissRequest = { supplierMenuExpanded = false }) {
                                suppliers.forEach { s ->
                                    DropdownMenuItem(
                                        text = {
                                            Column {
                                                Text(s.name, fontWeight = FontWeight.SemiBold)
                                                Text(s.address.ifBlank { s.corridor }, style = MaterialTheme.typography.labelSmall)
                                            }
                                        },
                                        onClick = {
                                            destinationName = s.name
                                            destinationAddress = s.address.ifBlank { s.corridor }
                                            destinationMapsUrl = s.mapsUrl
                                            destLat = 0.0
                                            destLng = 0.0
                                            supplierMenuExpanded = false
                                        }
                                    )
                                }
                            }
                        }
                    }
                    DestinationSourceMode.CUSTOM -> Unit
                }

                OutlinedTextField(value = destinationName, onValueChange = { destinationName = it }, label = { Text("Nombre del Destino *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = destinationAddress, onValueChange = { destinationAddress = it }, label = { Text("Dirección escrita") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = destinationMapsUrl, onValueChange = { destinationMapsUrl = it }, label = { Text("Enlace Google Maps (opcional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())

                if (liveRoute != null) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = CyanContainer.copy(alpha = 0.6f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Ruta estimada:", style = MaterialTheme.typography.labelMedium, color = CyanSecondary)
                            Text(
                                "${"%.1f".format(liveRoute.distanceKm)} km • ~${liveRoute.estimatedMinutes} min",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = NavyPrimary
                            )
                        }
                    }
                }

                Text("Motivo del traslado:", style = MaterialTheme.typography.labelMedium)
                val quickPurposes = listOf("Entrega de materiales", "Traslado de maquinaria", "Traslado de personal", "Retiro en proveedor")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    quickPurposes.forEach { p ->
                        FilterChip(selected = purpose == p, onClick = { purpose = p }, label = { Text(p) })
                    }
                }
                OutlinedTextField(value = purpose, onValueChange = { purpose = it }, label = { Text("Detalle del motivo") }, singleLine = true, modifier = Modifier.fillMaxWidth())

                if (existing != null) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = arrivalTime, onValueChange = { arrivalTime = it }, label = { Text("Llegada") }, singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = returnTime, onValueChange = { returnTime = it }, label = { Text("Retorno") }, singleLine = true, modifier = Modifier.weight(1f))
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        TransportTripStatus.entries.forEach { st ->
                            FilterChip(selected = status == st, onClick = { status = st }, label = { Text(st.label) })
                        }
                    }
                }

                OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("Observaciones / Combustible / Peaje") }, maxLines = 2, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val metrics = liveRoute ?: GeoDistanceHelper.calculateRoute(originPt, destPt)
                    onSave(
                        existing?.id,
                        tripCode.trim(),
                        driverName.trim(),
                        vehicleName.trim(),
                        vehiclePlate.trim().uppercase(),
                        originName.trim(),
                        originAddress.trim(),
                        originPt.latitude,
                        originPt.longitude,
                        destinationName.trim(),
                        destinationAddress.trim(),
                        destinationMapsUrl.trim(),
                        destPt.latitude,
                        destPt.longitude,
                        purpose.trim(),
                        todayDate,
                        departureTime.trim(),
                        arrivalTime.trim(),
                        returnTime.trim(),
                        metrics.distanceKm,
                        metrics.estimatedMinutes,
                        status,
                        notes.trim()
                    )
                },
                enabled = driverName.trim().length >= 2 && vehicleName.trim().length >= 2 && destinationName.trim().length >= 2,
                modifier = Modifier.testTag("transport_save_trip_button")
            ) { Text("Guardar Viaje") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}
