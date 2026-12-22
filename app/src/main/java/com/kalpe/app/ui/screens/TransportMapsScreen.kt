package com.kalpe.app.ui.screens

import com.kalpe.app.ui.components.spotlightTarget

import com.kalpe.app.ui.theme.kalpeColors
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
import androidx.compose.material3.FilterChip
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
import androidx.compose.runtime.LaunchedEffect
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
import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material.icons.rounded.GpsFixed
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.PersonOutline
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.rememberCoroutineScope
import com.kalpe.app.data.model.SharedWorkspace
import com.kalpe.app.data.util.DeviceLocationHelper
import com.kalpe.app.data.util.DeviceLocationResult
import com.kalpe.app.data.util.GeoGeocoderService
import kotlinx.coroutines.launch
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
import com.kalpe.app.ui.components.StatusPill
import com.kalpe.app.ui.components.formatUsd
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
    val requestNonce: String = "",
    val driverUserId: String = "",
    val driverWorkerId: String = "",
    val driverLat: Double = 0.0,
    val driverLng: Double = 0.0,
    val driverLocationAddress: String = "",
    val driverLocationUpdatedAt: String = ""
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TransportMapsScreen(
    snapshot: ErpWorkspaceSnapshot,
    activeWorkspace: SharedWorkspace? = null,
    currentUserId: String = "",
    currentUserName: String = "",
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
        requestNonce: String,
        driverUserId: String,
        driverWorkerId: String,
        driverLat: Double,
        driverLng: Double,
        driverLocationAddress: String,
        driverLocationUpdatedAt: String
    ) -> Unit,
    onUpdateDriverLocationLive: (
        tripId: String,
        driverLat: Double,
        driverLng: Double,
        driverLocationAddress: String,
        driverLocationUpdatedAt: String
    ) -> Unit = { _, _, _, _, _ -> },
    onDeleteTrip: (String) -> Unit,
    onNotify: (String) -> Unit,
    onOpenDeliveryNotePdf: ((DeliveryNote) -> Unit)? = null
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val company = snapshot.activeCompany
    val trips = snapshot.transportTrips

    var statusFilter by remember { mutableStateOf<TransportTripStatus?>(null) }
    var onlyMyTrips by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var selectedTripIdForMap by remember { mutableStateOf<String?>(null) }
    var showTripDialog by remember { mutableStateOf(false) }
    var editingTrip by remember { mutableStateOf<TransportTrip?>(null) }
    var queuedInitialStops by remember { mutableStateOf<List<TransportRouteStop>>(emptyList()) }
    var queuedInitialPurpose by remember { mutableStateOf("") }
    val selectedQueuedNoteIds = remember { mutableStateListOf<String>() }
    var isFetchingGps by remember { mutableStateOf(false) }
    var isGeocodingStops by remember { mutableStateOf(false) }
    var hasLocationPermission by remember {
        mutableStateOf(DeviceLocationHelper.hasLocationPermission(context))
    }
    var liveTrackingTripId by remember { mutableStateOf<String?>(null) }
    var liveGpsInfo by remember { mutableStateOf<DeviceLocationResult.Success?>(null) }
    var pendingGpsCallback by remember { mutableStateOf<((DeviceLocationResult.Success) -> Unit)?>(null) }
    var pendingLiveTripId by remember { mutableStateOf<String?>(null) }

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

    fun executeGpsFetch(onSuccess: (DeviceLocationResult.Success) -> Unit) {
        if (isFetchingGps) return
        scope.launch {
            isFetchingGps = true
            when (val res = DeviceLocationHelper.fetchCurrentLocation(context)) {
                is DeviceLocationResult.Success -> onSuccess(res)
                DeviceLocationResult.PermissionDenied -> {
                    hasLocationPermission = false
                    onNotify("Permiso de ubicación denegado. Actívalo en Ajustes para usar la dirección GPS real del chofer.")
                }
                DeviceLocationResult.LocationDisabled ->
                    onNotify("El GPS del teléfono está apagado. Enciende la ubicación del dispositivo e intenta de nuevo.")
                is DeviceLocationResult.Unavailable ->
                    onNotify(res.reason)
            }
            isFetchingGps = false
        }
    }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val granted = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        hasLocationPermission = granted
        val callback = pendingGpsCallback
        val pendingTripId = pendingLiveTripId
        pendingGpsCallback = null
        pendingLiveTripId = null
        if (granted) {
            if (callback != null) {
                executeGpsFetch(callback)
            } else if (!pendingTripId.isNullOrBlank()) {
                liveTrackingTripId = pendingTripId
                selectedTripIdForMap = pendingTripId
                onNotify("GPS en tiempo real activado para este viaje.")
            } else {
                onNotify("Acceso a ubicación en tiempo real habilitado.")
            }
        } else {
            onNotify("Se necesita permiso de ubicación para transmitir el GPS en tiempo real.")
        }
    }

    fun launchLocationPermissionPrompt() {
        locationPermissionLauncher.launch(
            arrayOf(
                Manifest.permission.ACCESS_COARSE_LOCATION,
                Manifest.permission.ACCESS_FINE_LOCATION
            )
        )
    }

    fun requestCurrentGps(onSuccess: (DeviceLocationResult.Success) -> Unit) {
        if (DeviceLocationHelper.hasLocationPermission(context)) {
            hasLocationPermission = true
            executeGpsFetch(onSuccess)
        } else {
            pendingLiveTripId = null
            pendingGpsCallback = onSuccess
            launchLocationPermissionPrompt()
        }
    }

    fun toggleLiveTracking(trip: TransportTrip) {
        if (liveTrackingTripId == trip.id) {
            liveTrackingTripId = null
            onNotify("Transmisión GPS en tiempo real detenida para ${trip.tripCode}.")
            return
        }
        if (!DeviceLocationHelper.hasLocationPermission(context)) {
            pendingGpsCallback = null
            pendingLiveTripId = trip.id
            launchLocationPermissionPrompt()
            return
        }
        if (!DeviceLocationHelper.isLocationEnabled(context)) {
            onNotify("Enciende el GPS del dispositivo para compartir tu ubicación en tiempo real.")
            return
        }
        hasLocationPermission = true
        liveTrackingTripId = trip.id
        selectedTripIdForMap = trip.id
        onNotify("Transmitiendo GPS en tiempo real para ${trip.tripCode}.")
    }

    LaunchedEffect(liveTrackingTripId) {
        val activeId = liveTrackingTripId ?: run {
            liveGpsInfo = null
            return@LaunchedEffect
        }
        DeviceLocationHelper.observeLocationUpdates(context, minTimeMs = 8_000L, minDistanceMeters = 12f)
            .collect { res ->
                when (res) {
                    is DeviceLocationResult.Success -> {
                        liveGpsInfo = res
                        onUpdateDriverLocationLive(
                            activeId,
                            res.latitude,
                            res.longitude,
                            res.address,
                            res.timestampIso
                        )
                    }
                    DeviceLocationResult.PermissionDenied -> {
                        hasLocationPermission = false
                        liveTrackingTripId = null
                        onNotify("Permiso de ubicación revocado. Actívalo para continuar compartiendo GPS en vivo.")
                    }
                    DeviceLocationResult.LocationDisabled -> {
                        liveTrackingTripId = null
                        onNotify("GPS desactivado en el dispositivo. Transmisión en tiempo real detenida.")
                    }
                    is DeviceLocationResult.Unavailable -> {
                        onNotify(res.reason)
                    }
                }
            }
    }

    LaunchedEffect(trips, liveTrackingTripId) {
        val tid = liveTrackingTripId ?: return@LaunchedEffect
        val tracked = trips.firstOrNull { it.id == tid }
        if (tracked == null || !tracked.statusEnum().occupiesResources()) {
            liveTrackingTripId = null
        }
    }

    fun dispatchTripSave(
        trip: TransportTrip,
        newStatus: TransportTripStatus,
        stops: List<TransportRouteStop>,
        activeStopId: String,
        dep: String = trip.departureTime,
        arr: String = trip.arrivalTime,
        ret: String = trip.returnTime,
        cancelReason: String = trip.cancelReason,
        earlyReason: String = trip.earlyReturnReason,
        originNameOverride: String = trip.originName,
        originAddrOverride: String = trip.originAddress,
        originLatOverride: Double = trip.originLat,
        originLngOverride: Double = trip.originLng,
        driverUserIdOverride: String = trip.driverUserId,
        driverWorkerIdOverride: String = trip.driverWorkerId,
        driverLatOverride: Double = trip.driverLat,
        driverLngOverride: Double = trip.driverLng,
        driverLocationAddrOverride: String = trip.driverLocationAddress,
        driverLocationUpdatedOverride: String = trip.driverLocationUpdatedAt
    ) {
        if (company == null) return
        val effectiveActive = stops.firstOrNull { it.stopId == activeStopId } ?: stops.firstOrNull()
        val orig = GeoDistanceHelper.resolveCoordinates(originLatOverride, originLngOverride, "", originAddrOverride, originNameOverride)
        var calculatedKm = 0.0
        var calculatedMins = 0
        var prev = orig
        stops.forEach { s ->
            val pt = GeoDistanceHelper.resolveCoordinates(s.latitude, s.longitude, s.mapsUrl, s.address, s.destinationName)
            val m = GeoDistanceHelper.calculateRoute(prev, pt)
            calculatedKm += m.distanceKm
            calculatedMins += m.estimatedMinutes
            if (pt.hasValidCoords()) prev = pt
        }
        val km = if (calculatedKm > 0.0) calculatedKm else trip.distanceKm
        val mins = if (calculatedMins > 0) calculatedMins else trip.estimatedMinutes
        onSaveTrip(
            trip.id, company.id, trip.tripCode, trip.driverName, trip.vehicleName, trip.vehiclePlate,
            originNameOverride, originAddrOverride, originLatOverride, originLngOverride,
            effectiveActive?.destinationName ?: trip.destinationName,
            effectiveActive?.address ?: trip.destinationAddress,
            effectiveActive?.mapsUrl ?: trip.destinationMapsUrl,
            effectiveActive?.latitude ?: trip.destinationLat,
            effectiveActive?.longitude ?: trip.destinationLng,
            trip.purpose, trip.tripDate.ifBlank { todayDateStr() }, dep, arr, ret,
            km, mins, newStatus, trip.notes,
            trip.linkedDocumentRef, trip.effectiveLinkedNoteIds(),
            stops, activeStopId,
            trip.odometerStartKm, trip.odometerEndKm, trip.fuelCostUsd, trip.tollCostUsd,
            cancelReason, earlyReason, trip.requestNonce,
            driverUserIdOverride, driverWorkerIdOverride,
            driverLatOverride, driverLngOverride,
            driverLocationAddrOverride, driverLocationUpdatedOverride
        )
    }

    fun openTripInGoogleMaps(trip: TransportTrip, navigateToNextStopOnly: Boolean = false) {
        val allStops = trip.parsedStops()
        val orderedStops = allStops.filter { it.statusEnum() != TransportStopStatus.OMITIDA }
            .ifEmpty { allStops }
        val hasAnyTarget = orderedStops.any {
            GeoDistanceHelper.resolveCoordinates(it.latitude, it.longitude, it.mapsUrl, it.address, it.destinationName).hasValidCoords() ||
                it.address.isNotBlank() ||
                it.destinationName.isNotBlank()
        } || trip.destinationAddress.isNotBlank() || trip.destinationName.isNotBlank() ||
            GeoDistanceHelper.hasValidCoords(trip.destinationLat, trip.destinationLng)
        if (!hasAnyTarget) {
            onNotify("Agrega al menos una dirección o enlace de Maps antes de abrir la ruta.")
            return
        }
        val originLatEff = if (trip.hasDriverGps()) trip.driverLat else trip.originLat
        val originLngEff = if (trip.hasDriverGps()) trip.driverLng else trip.originLng
        val originAddrEff = if (trip.hasDriverGps()) trip.driverLocationAddress else trip.originAddress.ifBlank { trip.originName }
        val originPt = GeoDistanceHelper.resolveCoordinates(originLatEff, originLngEff, "", originAddrEff, trip.originName)
        val hasRealOrigin = originPt.hasValidCoords()

        if (navigateToNextStopOnly) {
            val targetStop = trip.activeStop()?.takeIf { !it.statusEnum().isTerminal() }
                ?: orderedStops.firstOrNull { !it.statusEnum().isTerminal() }
                ?: orderedStops.firstOrNull()
            val opened = GeoDistanceHelper.openGoogleMapsDirections(
                context = context,
                originAddress = originAddrEff,
                originLat = if (hasRealOrigin) originPt.latitude else 0.0,
                originLng = if (hasRealOrigin) originPt.longitude else 0.0,
                destAddress = (targetStop?.address ?: trip.destinationAddress).ifBlank { targetStop?.destinationName ?: trip.destinationName },
                destMapsUrl = targetStop?.mapsUrl ?: trip.destinationMapsUrl,
                destLat = targetStop?.latitude ?: trip.destinationLat,
                destLng = targetStop?.longitude ?: trip.destinationLng,
                fallbackRegion = "Venezuela",
                useMyLocationFallback = !hasRealOrigin,
                navigateAction = true
            )
            if (!opened) {
                onNotify("No se encontró Google Maps ni un navegador compatible para abrir la navegación.")
            }
            return
        }

        val opened = if (orderedStops.size >= 2) {
            val destinationList = orderedStops.map {
                GeoDistanceHelper.resolveCoordinates(it.latitude, it.longitude, it.mapsUrl, it.address, it.destinationName)
            }
            if (orderedStops.size > 10) {
                onNotify("Google Maps muestra hasta 10 paradas por ruta. Navega por tramos para las paradas adicionales.")
            }
            GeoDistanceHelper.openGoogleMapsMultiStopDirections(
                context = context,
                origin = if (hasRealOrigin) originPt else com.kalpe.app.data.util.GeoPoint(0.0, 0.0),
                originAddress = originAddrEff,
                orderedStops = destinationList,
                stopAddresses = orderedStops.map { it.address.ifBlank { it.destinationName } },
                fallbackRegion = "Venezuela",
                useMyLocationFallback = !hasRealOrigin,
                navigateAction = false
            )
        } else {
            val single = orderedStops.firstOrNull()
            GeoDistanceHelper.openGoogleMapsDirections(
                context = context,
                originAddress = originAddrEff,
                originLat = if (hasRealOrigin) originPt.latitude else 0.0,
                originLng = if (hasRealOrigin) originPt.longitude else 0.0,
                destAddress = (single?.address ?: trip.destinationAddress).ifBlank { single?.destinationName ?: trip.destinationName },
                destMapsUrl = single?.mapsUrl ?: trip.destinationMapsUrl,
                destLat = single?.latitude ?: trip.destinationLat,
                destLng = single?.longitude ?: trip.destinationLng,
                fallbackRegion = "Venezuela",
                useMyLocationFallback = !hasRealOrigin,
                navigateAction = false
            )
        }
        if (!opened) {
            onNotify("No se encontró Google Maps ni un navegador compatible para abrir la ruta.")
        }
    }

    fun geocodeMissingStopsAndSave(trip: TransportTrip) {
        if (isGeocodingStops) return
        val stops = trip.parsedStops()
        val missingIndices = stops.mapIndexedNotNull { idx, stop ->
            val pt = GeoDistanceHelper.resolveCoordinates(stop.latitude, stop.longitude, stop.mapsUrl, stop.address, stop.destinationName)
            if (!pt.hasValidCoords()) idx else null
        }
        if (missingIndices.isEmpty()) {
            onNotify("Todas las paradas de ${trip.tripCode} ya tienen coordenadas exactas.")
            return
        }
        scope.launch {
            isGeocodingStops = true
            var foundCount = 0
            val updated = stops.toMutableList()
            for (idx in missingIndices) {
                val s = updated[idx]
                val query = GeoDistanceHelper.contextualizeAddress(s.address.ifBlank { s.destinationName }, "Venezuela")
                val match = GeoGeocoderService.searchPlaces(query, limit = 1, countryBias = "ve").firstOrNull()
                if (match != null) {
                    foundCount++
                    updated[idx] = s.copy(
                        latitude = match.latitude,
                        longitude = match.longitude,
                        address = s.address.ifBlank { match.displayName },
                        mapsUrl = GeoDistanceHelper.buildGoogleMapsSearchUrl(match.displayName, match.latitude, match.longitude)
                    )
                }
            }
            isGeocodingStops = false
            if (foundCount > 0) {
                dispatchTripSave(
                    trip = trip,
                    newStatus = trip.statusEnum(),
                    stops = updated,
                    activeStopId = trip.activeStopId
                )
                onNotify("Se ubicaron $foundCount de ${missingIndices.size} parada(s) en el mapa para mayor precisión.")
            } else {
                onNotify("No se encontraron coordenadas automáticas. Edita la parada y selecciona el pin manualmente.")
            }
        }
    }

    val myTripsCount = remember(trips, currentUserId) {
        if (currentUserId.isBlank()) 0 else trips.count { it.driverUserId == currentUserId }
    }
    val filteredTrips = remember(trips, statusFilter, onlyMyTrips, currentUserId, searchQuery) {
        trips.filter { trip ->
            val matchesStatus = statusFilter == null || trip.statusEnum() == statusFilter
            val matchesMine = !onlyMyTrips || (currentUserId.isNotBlank() && trip.driverUserId == currentUserId)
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
            matchesStatus && matchesMine && matchesQuery
        }
    }
    val selectedTripForMap = remember(trips, filteredTrips, selectedTripIdForMap) {
        trips.firstOrNull { it.id == selectedTripIdForMap } ?: filteredTrips.firstOrNull() ?: trips.firstOrNull()
    }
    val activeCount = trips.count { it.statusEnum().occupiesResources() }
    val pendingDispatchCount = trips.count { it.statusEnum() == TransportTripStatus.PROGRAMADO }
    val totalKm = trips.sumOf { it.distanceKm }
    val pendingDispatchQueue = remember(snapshot.deliveryNotes) {
        snapshot.deliveryNotes.filter { it.isQueuedForTransport() }
    }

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
                    modifier = Modifier
                        .testTag("transport_add_trip_fab")
                        .spotlightTarget("transport_add_trip_fab")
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
                        accentColor = kalpeColors.slate,
                        modifier = Modifier.weight(1f)
                    )
                    KpiCard(
                        title = "Distancia Acumulada",
                        value = "%.1f km".format(totalKm),
                        subtitle = "${trips.size} viajes totales",
                        icon = Icons.Rounded.Route,
                        accentColor = kalpeColors.success,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // Foreground Real-Time GPS Status & Permission Banner
            if (!hasLocationPermission || liveTrackingTripId != null) {
                item {
                    val activeLiveTrip = trips.firstOrNull { it.id == liveTrackingTripId }
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (!hasLocationPermission) {
                            kalpeColors.warningContainer.copy(alpha = 0.55f)
                        } else {
                            kalpeColors.successContainer.copy(alpha = 0.55f)
                        },
                        border = BorderStroke(
                            1.dp,
                            if (!hasLocationPermission) kalpeColors.warning.copy(alpha = 0.45f)
                            else kalpeColors.success.copy(alpha = 0.55f)
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.GpsFixed,
                                contentDescription = null,
                                tint = if (!hasLocationPermission) kalpeColors.warning else kalpeColors.success,
                                modifier = Modifier.size(20.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                if (!hasLocationPermission) {
                                    Text(
                                        text = "Ubicación GPS en tiempo real desactivada",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "Autoriza el acceso GPS en primer plano para rastrear choferes y despachos en el mapa.",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                } else {
                                    val liveCoordText = liveGpsInfo?.let {
                                        it.address.ifBlank { "%.5f, %.5f".format(it.latitude, it.longitude) }
                                    } ?: "Sincronizando señal GPS..."
                                    Text(
                                        text = "GPS en Tiempo Real Activo • ${activeLiveTrip?.tripCode ?: ""}",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = kalpeColors.success
                                    )
                                    Text(
                                        text = liveCoordText,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            if (!hasLocationPermission) {
                                FilledTonalButton(
                                    onClick = {
                                        pendingGpsCallback = null
                                        pendingLiveTripId = null
                                        launchLocationPermissionPrompt()
                                    },
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("transport_enable_location_button")
                                ) {
                                    Text("Permitir GPS")
                                }
                            } else {
                                OutlinedButton(
                                    onClick = { liveTrackingTripId = null },
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("transport_stop_live_gps_button")
                                ) {
                                    Text("Detener")
                                }
                            }
                        }
                    }
                }
            }

            if (pendingDispatchQueue.isNotEmpty()) {
                item(key = "transport_pending_dispatch_queue") {
                    fun openQueueNotesInDialog(notesToAssign: List<DeliveryNote>) {
                        if (notesToAssign.isEmpty()) return
                        val builtStops = notesToAssign.mapIndexed { idx, note ->
                            val matchedClient = snapshot.clients.firstOrNull { c ->
                                (note.clientId.isNotBlank() && c.id == note.clientId) ||
                                    c.name.equals(note.clientName, ignoreCase = true)
                            }
                            val pt = GeoDistanceHelper.resolveCoordinates(
                                matchedClient?.latitude ?: 0.0,
                                matchedClient?.longitude ?: 0.0,
                                matchedClient?.mapsUrl.orEmpty(),
                                matchedClient?.address.orEmpty(),
                                matchedClient?.name ?: note.clientName
                            )
                            TransportRouteStop(
                                stopId = "stop_${System.currentTimeMillis()}_${idx + 1}",
                                order = idx + 1,
                                destinationType = if (note.specialServiceId.isNotBlank()) "SERVICIO_ESPECIAL" else "CLIENTE",
                                destinationName = matchedClient?.name ?: note.clientName,
                                address = matchedClient?.address.orEmpty(),
                                mapsUrl = matchedClient?.mapsUrl.orEmpty(),
                                latitude = pt.latitude,
                                longitude = pt.longitude,
                                linkedDeliveryNoteId = note.id,
                                linkedDeliveryNoteCode = note.controlNumber,
                                status = TransportStopStatus.PENDIENTE.code,
                                notes = if (note.receiverName.isNotBlank()) "Recibe: ${note.receiverName}" else ""
                            )
                        }
                        editingTrip = null
                        queuedInitialStops = builtStops
                        queuedInitialPurpose = if (notesToAssign.size == 1) {
                            "Despacho Nota ${notesToAssign.first().controlNumber} — ${notesToAssign.first().clientName}"
                        } else {
                            "Despacho consolidado (${notesToAssign.joinToString(", ") { it.controlNumber }})"
                        }
                        selectedQueuedNoteIds.clear()
                        showTripDialog = true
                    }

                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = AmberContainer.copy(alpha = 0.45f),
                        border = BorderStroke(1.dp, AmberTertiary.copy(alpha = 0.5f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("transport_dispatch_queue_card")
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
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Solicitudes de Despacho Pendientes (${pendingDispatchQueue.size})",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                    Text(
                                        text = "Notas de Entrega marcadas para ruta desde Almacén. Asigna individualmente o agrupa en 1 viaje.",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            if (selectedQueuedNoteIds.isNotEmpty() || pendingDispatchQueue.size > 1) {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    if (selectedQueuedNoteIds.isNotEmpty()) {
                                        Button(
                                            onClick = {
                                                val chosen = pendingDispatchQueue.filter { it.id in selectedQueuedNoteIds }
                                                openQueueNotesInDialog(chosen)
                                            },
                                            modifier = Modifier.testTag("transport_queue_assign_selected_btn")
                                        ) {
                                            Text("Agrupar Seleccionadas (${selectedQueuedNoteIds.size})")
                                        }
                                    }
                                    if (pendingDispatchQueue.size > 1) {
                                        OutlinedButton(
                                            onClick = { openQueueNotesInDialog(pendingDispatchQueue) },
                                            modifier = Modifier.testTag("transport_queue_assign_all_btn")
                                        ) {
                                            Text("Agrupar Todas (${pendingDispatchQueue.size})")
                                        }
                                    }
                                }
                            }

                            pendingDispatchQueue.forEach { note ->
                                val isChecked = note.id in selectedQueuedNoteIds
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.surface,
                                    border = BorderStroke(
                                        1.dp,
                                        if (isChecked) NavyPrimary else MaterialTheme.colorScheme.outlineVariant
                                    ),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        androidx.compose.material3.Checkbox(
                                            checked = isChecked,
                                            onCheckedChange = { checked ->
                                                if (checked) {
                                                    if (note.id !in selectedQueuedNoteIds) selectedQueuedNoteIds.add(note.id)
                                                } else {
                                                    selectedQueuedNoteIds.remove(note.id)
                                                }
                                            }
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Row(
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = note.controlNumber,
                                                    style = MaterialTheme.typography.labelLarge,
                                                    fontWeight = FontWeight.Bold,
                                                    color = MaterialTheme.colorScheme.primary
                                                )
                                                StatusPill(
                                                    label = if (note.dispatchStatus.equals("EN_RUTA", true)) "Urgente" else note.dispatchStatus,
                                                    containerColor = if (note.dispatchStatus.equals("EN_RUTA", true)) CrimsonContainer else AmberContainer,
                                                    contentColor = if (note.dispatchStatus.equals("EN_RUTA", true)) CrimsonDanger else AmberTertiary
                                                )
                                            }
                                            Text(
                                                text = note.clientName,
                                                style = MaterialTheme.typography.bodySmall,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = "${note.parsedItems().size} ítem(s) • ${formatUsd(note.totalUsd)}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Button(
                                            onClick = { openQueueNotesInDialog(listOf(note)) },
                                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                            modifier = Modifier.testTag("assign_queue_note_${note.id}")
                                        ) {
                                            Text("Asignar Ruta")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Real Interactive Leaflet + OSM Multi-Stop Route Map
            item {
                val activeTrip = selectedTripForMap ?: filteredTrips.firstOrNull()
                InteractiveRouteMapCard(
                    company = company,
                    trip = activeTrip,
                    isGeocodingStops = isGeocodingStops,
                    isLiveTracking = activeTrip != null && liveTrackingTripId == activeTrip.id,
                    onGeocodeMissingStops = { trip -> geocodeMissingStopsAndSave(trip) },
                    onOpenGoogleMaps = { trip -> openTripInGoogleMaps(trip, navigateToNextStopOnly = false) }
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
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("transport_search_input")
                        .spotlightTarget("transport_search_input")
                )
            }

            item {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Surface(
                        onClick = { statusFilter = null; onlyMyTrips = false },
                        shape = RoundedCornerShape(20.dp),
                        color = if (statusFilter == null && !onlyMyTrips) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, if (statusFilter == null && !onlyMyTrips) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Row(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                "Todos (${trips.size})",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (statusFilter == null && !onlyMyTrips) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                    if (currentUserId.isNotBlank()) {
                        Surface(
                            onClick = { onlyMyTrips = !onlyMyTrips },
                            shape = RoundedCornerShape(20.dp),
                            color = if (onlyMyTrips) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, if (onlyMyTrips) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("transport_my_trips_chip")
                        ) {
                            Row(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    "Mis viajes ($myTripsCount)",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (onlyMyTrips) MaterialTheme.colorScheme.onSecondary else MaterialTheme.colorScheme.onSurface
                                )
                            }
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
                        isAssignedToCurrentUser = currentUserId.isNotBlank() && trip.driverUserId == currentUserId,
                        isFetchingGps = isFetchingGps,
                        isLiveTracking = liveTrackingTripId == trip.id,
                        onSelectForMap = { selectedTripIdForMap = trip.id },
                        onToggleLiveTracking = { toggleLiveTracking(trip) },
                        onUpdateDriverGps = {
                            requestCurrentGps { loc ->
                                dispatchTripSave(
                                    trip = trip,
                                    newStatus = trip.statusEnum(),
                                    stops = trip.parsedStops(),
                                    activeStopId = trip.activeStopId,
                                    originNameOverride = "Ubicación GPS Chofer",
                                    originAddrOverride = loc.address,
                                    originLatOverride = loc.latitude,
                                    originLngOverride = loc.longitude,
                                    driverLatOverride = loc.latitude,
                                    driverLngOverride = loc.longitude,
                                    driverLocationAddrOverride = loc.address,
                                    driverLocationUpdatedOverride = loc.timestampIso
                                )
                                onNotify("Ubicación actual del chofer actualizada: ${loc.address.take(70)}")
                            }
                        },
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
                                val shouldGrabGps = DeviceLocationHelper.hasLocationPermission(context) &&
                                    DeviceLocationHelper.isLocationEnabled(context) &&
                                    (trip.driverUserId.isBlank() || trip.driverUserId == currentUserId)
                                if (shouldGrabGps) {
                                    liveTrackingTripId = trip.id
                                    selectedTripIdForMap = trip.id
                                    scope.launch {
                                        val locRes = DeviceLocationHelper.fetchCurrentLocation(context, timeoutMs = 4_500L)
                                        val gpsOk = locRes as? DeviceLocationResult.Success
                                        dispatchTripSave(
                                            trip = trip,
                                            newStatus = TransportTripStatus.EN_RUTA,
                                            stops = stops,
                                            activeStopId = firstId,
                                            dep = trip.departureTime.ifBlank { nowTimeStr() },
                                            originNameOverride = if (gpsOk != null) "Ubicación GPS de Salida" else trip.originName,
                                            originAddrOverride = gpsOk?.address ?: trip.originAddress,
                                            originLatOverride = gpsOk?.latitude ?: trip.originLat,
                                            originLngOverride = gpsOk?.longitude ?: trip.originLng,
                                            driverLatOverride = gpsOk?.latitude ?: trip.driverLat,
                                            driverLngOverride = gpsOk?.longitude ?: trip.driverLng,
                                            driverLocationAddrOverride = gpsOk?.address ?: trip.driverLocationAddress,
                                            driverLocationUpdatedOverride = gpsOk?.timestampIso ?: trip.driverLocationUpdatedAt
                                        )
                                    }
                                } else {
                                    dispatchTripSave(
                                        trip = trip,
                                        newStatus = TransportTripStatus.EN_RUTA,
                                        stops = stops,
                                        activeStopId = firstId,
                                        dep = trip.departureTime.ifBlank { nowTimeStr() }
                                    )
                                }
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
                            if (liveTrackingTripId == trip.id) {
                                liveTrackingTripId = null
                            }
                            dispatchTripSave(
                                trip = trip,
                                newStatus = TransportTripStatus.COMPLETADO,
                                stops = trip.parsedStops(),
                                activeStopId = trip.activeStopId,
                                ret = nowTimeStr()
                            )
                        },
                        onCancelTrip = { cancelTargetTrip = trip },
                        onOpenMaps = { openTripInGoogleMaps(trip, navigateToNextStopOnly = false) },
                        onNavigateNextStop = { openTripInGoogleMaps(trip, navigateToNextStopOnly = true) },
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
                            border = BorderStroke(1.dp, kalpeColors.navy.copy(alpha = 0.4f)),
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                        ) {
                            Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.Navigation, contentDescription = null, tint = kalpeColors.navy, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Column(Modifier.weight(1f)) {
                                    Text("${stop.order}. ${stop.destinationName}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                    if (stop.linkedDeliveryNoteCode.isNotBlank()) {
                                        Text("Nota: ${stop.linkedDeliveryNoteCode}", style = MonoStyle, color = kalpeColors.slate)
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
                        color = kalpeColors.warning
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
            activeWorkspace = activeWorkspace,
            currentUserId = currentUserId,
            currentUserName = currentUserName,
            existing = editingTrip,
            initialStops = if (editingTrip == null) queuedInitialStops else emptyList(),
            initialPurpose = if (editingTrip == null) queuedInitialPurpose else "",
            existingCount = trips.size,
            workers = snapshot.workers,
            allWorkers = snapshot.allWorkers,
            workerLoans = snapshot.workerLoans,
            allTransportTrips = snapshot.allTransportTrips,
            clients = snapshot.clients,
            suppliers = snapshot.suppliers,
            specialServices = snapshot.specialServices,
            deliveryNotes = snapshot.deliveryNotes,
            companyVehicles = snapshot.companyFixedAssets.filter { it.isVehicle() },
            isFetchingGps = isFetchingGps,
            onRequestCurrentGps = ::requestCurrentGps,
            onNotify = onNotify,
            onDismiss = {
                showTripDialog = false
                queuedInitialStops = emptyList()
                queuedInitialPurpose = ""
            },
            onSave = { sub ->
                onSaveTrip(
                    sub.existingId, company.id, sub.tripCode, sub.driverName, sub.vehicleName, sub.vehiclePlate,
                    sub.originName, sub.originAddress, sub.originLat, sub.originLng,
                    sub.destinationName, sub.destinationAddress, sub.destinationMapsUrl, sub.destinationLat, sub.destinationLng,
                    sub.purpose, sub.tripDate, sub.departureTime, sub.arrivalTime, sub.returnTime,
                    sub.distanceKm, sub.estimatedMinutes, sub.status, sub.notes,
                    sub.linkedDocumentRef, sub.linkedDeliveryNoteIds, sub.stops, sub.activeStopId,
                    sub.odometerStartKm, sub.odometerEndKm, sub.fuelCostUsd, sub.tollCostUsd,
                    sub.cancelReason, sub.earlyReturnReason, sub.requestNonce,
                    sub.driverUserId, sub.driverWorkerId,
                    sub.driverLat, sub.driverLng,
                    sub.driverLocationAddress, sub.driverLocationUpdatedAt
                )
                showTripDialog = false
                queuedInitialStops = emptyList()
                queuedInitialPurpose = ""
            }
        )
    }
}

@Composable
private fun InteractiveRouteMapCard(
    company: Company?,
    trip: TransportTrip?,
    isGeocodingStops: Boolean,
    isLiveTracking: Boolean = false,
    onGeocodeMissingStops: (TransportTrip) -> Unit,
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
    val driverPt = remember(trip) {
        if (trip != null && trip.hasDriverGps()) {
            GeoDistanceHelper.resolveCoordinates(
                explicitLat = trip.driverLat,
                explicitLng = trip.driverLng,
                address = trip.driverLocationAddress,
                name = "GPS Chofer"
            )
        } else null
    }
    val stops = remember(trip) { trip?.parsedStops().orEmpty() }
    val missingCoordCount = remember(stops) {
        stops.count { stop ->
            !GeoDistanceHelper.resolveCoordinates(stop.latitude, stop.longitude, stop.mapsUrl, stop.address, stop.destinationName).hasValidCoords()
        }
    }
    val pins = remember(trip, originPt, driverPt, stops) {
        val list = mutableListOf(
            MapRoutePin(
                label = "Sede: ${originPt.label}",
                latitude = originPt.latitude,
                longitude = originPt.longitude,
                role = "ORIGIN",
                orderNumber = 0
            )
        )
        if (driverPt != null && GeoDistanceHelper.hasValidCoords(driverPt.latitude, driverPt.longitude)) {
            list += MapRoutePin(
                label = "GPS Chofer: ${trip?.driverLocationAddress?.ifBlank { driverPt.label } ?: driverPt.label}",
                latitude = driverPt.latitude,
                longitude = driverPt.longitude,
                role = "DRIVER_GPS",
                orderNumber = 0
            )
        }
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
                    Icon(Icons.Rounded.Map, contentDescription = null, tint = kalpeColors.navy, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (trip != null) "Ruta OSM • ${trip.tripCode}" else "Mapa Operativo OSM",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (isLiveTracking) {
                        ErpStatusPill(
                            label = "EN VIVO",
                            containerColor = kalpeColors.successContainer,
                            contentColor = kalpeColors.success
                        )
                    }
                    if (trip != null && trip.distanceKm > 0.0) {
                        ErpStatusPill(
                            label = if (trip.estimatedMinutes > 0) "${"%.1f".format(trip.distanceKm)} km • ~${trip.estimatedMinutes} min" else "${"%.1f".format(trip.distanceKm)} km",
                            containerColor = kalpeColors.slateContainer,
                            contentColor = kalpeColors.slate
                        )
                    }
                }
            }

            InteractiveRouteWebMap(
                pins = pins,
                height = 240.dp
            )

            if (trip != null && trip.hasDriverGps()) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = kalpeColors.successContainer.copy(alpha = 0.28f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Rounded.GpsFixed, contentDescription = null, tint = kalpeColors.success, modifier = Modifier.size(16.dp))
                        Text(
                            text = "Posición Chofer: ${trip.driverLocationAddress.ifBlank { "%.5f, %.5f".format(trip.driverLat, trip.driverLng) }}${if (trip.driverLocationUpdatedAt.isNotBlank()) " • ${trip.driverLocationUpdatedAt}" else ""}",
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            if (trip != null && missingCoordCount > 0) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Rounded.LocationOn, contentDescription = null, tint = kalpeColors.warning, modifier = Modifier.size(18.dp))
                        Text(
                            text = "$missingCoordCount parada(s) sin coordenadas exactas.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                        FilledTonalButton(
                            enabled = !isGeocodingStops,
                            onClick = { onGeocodeMissingStops(trip) },
                            modifier = Modifier.heightIn(min = 48.dp).testTag("transport_geocode_stops_button")
                        ) {
                            if (isGeocodingStops) {
                                CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                            } else {
                                Text("Ubicar en mapa", style = MaterialTheme.typography.labelSmall)
                            }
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
    isAssignedToCurrentUser: Boolean,
    isFetchingGps: Boolean,
    isLiveTracking: Boolean = false,
    onSelectForMap: () -> Unit,
    onToggleLiveTracking: () -> Unit = {},
    onUpdateDriverGps: () -> Unit,
    onStartDeparture: () -> Unit,
    onArriveActiveStop: (TransportRouteStop) -> Unit,
    onPickNextStop: () -> Unit,
    onSkipStop: (TransportRouteStop) -> Unit,
    onStartReturn: () -> Unit,
    onCompleteReturn: () -> Unit,
    onCancelTrip: () -> Unit,
    onOpenMaps: () -> Unit,
    onNavigateNextStop: () -> Unit,
    onOpenNotePdf: ((DeliveryNote) -> Unit)?,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val st = trip.statusEnum()
    val (bg, fg) = when (st) {
        TransportTripStatus.PROGRAMADO -> kalpeColors.navyContainer to kalpeColors.navy
        TransportTripStatus.EN_RUTA -> kalpeColors.warningContainer to kalpeColors.warning
        TransportTripStatus.LLEGO -> kalpeColors.slateContainer to kalpeColors.slate
        TransportTripStatus.RETORNANDO -> kalpeColors.slateContainer to kalpeColors.navy
        TransportTripStatus.COMPLETADO -> kalpeColors.successContainer to kalpeColors.success
        TransportTripStatus.CANCELADO -> kalpeColors.dangerContainer to kalpeColors.danger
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
                        ErpStatusPill(label = trip.tripCode, containerColor = kalpeColors.navyContainer, contentColor = kalpeColors.navy)
                        if (trip.distanceKm > 0) {
                            ErpStatusPill(label = "%.1f km".format(trip.distanceKm), containerColor = kalpeColors.slateContainer, contentColor = kalpeColors.slate)
                        }
                        if (isAssignedToCurrentUser) {
                            ErpStatusPill(
                                label = "Tu ruta asignada",
                                containerColor = kalpeColors.successContainer,
                                contentColor = kalpeColors.success,
                                icon = Icons.Rounded.PersonOutline
                            )
                        } else if (trip.driverUserId.isNotBlank()) {
                            ErpStatusPill(
                                label = "Chofer vinculado",
                                containerColor = kalpeColors.navyContainer,
                                contentColor = kalpeColors.navy,
                                icon = Icons.Rounded.PersonOutline
                            )
                        }
                        if (trip.effectiveLinkedNoteIds().isNotEmpty()) {
                            ErpStatusPill(
                                label = "Nota Vinculada (${trip.effectiveLinkedNoteIds().size})",
                                containerColor = kalpeColors.successContainer,
                                contentColor = kalpeColors.success,
                                icon = Icons.Rounded.Lock
                            )
                        }
                        if (isDelayed) {
                            ErpStatusPill(
                                label = "RETRASO",
                                containerColor = kalpeColors.dangerContainer,
                                contentColor = kalpeColors.danger,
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

            if (trip.hasDriverGps() || isLiveTracking) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = kalpeColors.successContainer.copy(alpha = if (isLiveTracking) 0.42f else 0.25f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Rounded.GpsFixed, contentDescription = null, tint = kalpeColors.success, modifier = Modifier.size(14.dp))
                        val gpsPrefix = if (isLiveTracking) "GPS en vivo" else "Ubicación GPS"
                        val gpsBody = if (trip.hasDriverGps()) {
                            "${trip.driverLocationAddress.ifBlank { "%.5f, %.5f".format(trip.driverLat, trip.driverLng) }}${if (trip.driverLocationUpdatedAt.isNotBlank()) " (${trip.driverLocationUpdatedAt.takeLast(5)})" else ""}"
                        } else {
                            "Esperando señal satelital..."
                        }
                        Text(
                            text = "$gpsPrefix: $gpsBody",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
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
                            TransportStopStatus.LLEGADO -> kalpeColors.successContainer to kalpeColors.success
                            TransportStopStatus.EN_CURSO -> kalpeColors.slateContainer to kalpeColors.slate
                            TransportStopStatus.OMITIDA -> kalpeColors.dangerContainer to kalpeColors.danger
                            TransportStopStatus.PENDIENTE -> kalpeColors.warningContainer to kalpeColors.warning
                        }
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = sBg.copy(alpha = 0.35f),
                            border = BorderStroke(
                                width = if (stop.stopId == activeStop?.stopId && st.occupiesResources()) 1.5.dp else 1.dp,
                                color = if (stop.stopId == activeStop?.stopId && st.occupiesResources()) kalpeColors.navy else sFg.copy(alpha = 0.3f)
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
                                            Icon(Icons.Rounded.SkipNext, contentDescription = "Omitir parada", tint = kalpeColors.warning, modifier = Modifier.size(18.dp))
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
                Text("Cancelado: ${trip.cancelReason}", style = MaterialTheme.typography.labelSmall, color = kalpeColors.danger)
            }
            if (trip.earlyReturnReason.isNotBlank()) {
                Text("Retorno anticipado: ${trip.earlyReturnReason}", style = MaterialTheme.typography.labelSmall, color = kalpeColors.warning)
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
                            Icon(Icons.Rounded.Cancel, contentDescription = null, tint = kalpeColors.danger, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Cancelar", color = kalpeColors.danger)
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
                if (st.occupiesResources()) {
                    FilledTonalButton(
                        onClick = onToggleLiveTracking,
                        modifier = Modifier.heightIn(min = 48.dp).testTag("transport_live_gps_${trip.id}")
                    ) {
                        Icon(Icons.Rounded.GpsFixed, contentDescription = null, tint = if (isLiveTracking) kalpeColors.success else MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(if (isLiveTracking) "Detener GPS" else "GPS en Vivo")
                    }
                }
                if (st == TransportTripStatus.PROGRAMADO || st == TransportTripStatus.EN_RUTA || st == TransportTripStatus.LLEGO) {
                    OutlinedButton(
                        enabled = !isFetchingGps,
                        onClick = onUpdateDriverGps,
                        modifier = Modifier.heightIn(min = 48.dp).testTag("transport_gps_${trip.id}")
                    ) {
                        if (isFetchingGps) {
                            CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Rounded.MyLocation, contentDescription = null, modifier = Modifier.size(16.dp))
                        }
                        Spacer(Modifier.width(4.dp))
                        Text("Mi GPS")
                    }
                    if (stops.isNotEmpty() && pendingStops.isNotEmpty()) {
                        OutlinedButton(
                            onClick = onNavigateNextStop,
                            modifier = Modifier.heightIn(min = 48.dp).testTag("transport_nav_next_${trip.id}")
                        ) {
                            Icon(Icons.Rounded.Route, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Ir a Parada")
                        }
                    }
                }
                OutlinedButton(onClick = onEdit, modifier = Modifier.heightIn(min = 48.dp)) {
                    Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Editar")
                }
                if (st == TransportTripStatus.PROGRAMADO || st == TransportTripStatus.COMPLETADO || st == TransportTripStatus.CANCELADO) {
                    IconButton(onClick = onDelete) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Eliminar viaje", tint = kalpeColors.danger)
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
    activeWorkspace: SharedWorkspace?,
    currentUserId: String,
    currentUserName: String,
    existing: TransportTrip?,
    initialStops: List<TransportRouteStop> = emptyList(),
    initialPurpose: String = "",
    existingCount: Int,
    workers: List<Worker>,
    allWorkers: List<Worker>,
    workerLoans: List<WorkerLoan>,
    allTransportTrips: List<TransportTrip>,
    clients: List<ClientSite>,
    suppliers: List<Supplier>,
    specialServices: List<SpecialService>,
    deliveryNotes: List<DeliveryNote>,
    companyVehicles: List<com.kalpe.app.data.model.CompanyFixedAsset> = emptyList(),
    isFetchingGps: Boolean,
    onRequestCurrentGps: ((DeviceLocationResult.Success) -> Unit) -> Unit,
    onNotify: (String) -> Unit,
    onDismiss: () -> Unit,
    onSave: (TransportTripSubmit) -> Unit
) {
    val nowTime = remember { SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date()) }
    val todayDate = remember { SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()).format(Date()) }
    val scope = rememberCoroutineScope()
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
            .map { Triple(it.fullName, it.id, "${it.fullName} • Chofer (${company.shortName})") }
        val loaned = workerLoans
            .filter { loan ->
                if (!loan.isCurrentlyActive() || loan.borrowingCompanyId != company.id) return@filter false
                val linkedWorker = allById[loan.workerId]
                val effectiveRole = loan.workerRole.ifBlank { linkedWorker?.role.orEmpty() }
                val isActive = linkedWorker == null || linkedWorker.statusEnum() == WorkerStatus.ACTIVO
                isActive && effectiveRole.contains("CHOFER", ignoreCase = true)
            }
            .map { Triple(it.workerName, it.workerId, "${it.workerName} • Chofer (Prestado por ${it.hiringCompanyName})") }
        (native + loaned)
            .distinctBy { it.first.trim().lowercase(Locale.ROOT) }
            .filter { (name, _, _) -> name.trim().lowercase(Locale.ROOT) !in busyDriversMap }
    }

    val workspaceUsers = remember(activeWorkspace, currentUserId, currentUserName) {
        if (activeWorkspace != null && activeWorkspace.memberUids.isNotEmpty()) {
            activeWorkspace.memberUids.map { uid ->
                val name = activeWorkspace.memberNames[uid]?.trim().orEmpty()
                    .ifBlank { activeWorkspace.memberEmails[uid]?.substringBefore("@").orEmpty() }
                    .ifBlank { "Usuario" }
                val roleLabel = activeWorkspace.roleLabelForCode(activeWorkspace.roleCodeForUser(uid))
                Triple(uid, name, "$name • $roleLabel")
            }
        } else if (currentUserId.isNotBlank()) {
            val cleanName = currentUserName.ifBlank { "Mi usuario" }
            listOf(Triple(currentUserId, cleanName, "$cleanName • Tu cuenta"))
        } else {
            emptyList()
        }
    }

    // Notes eligible to attach (showing locked ones with lock label)
    val outboundNotes = remember(deliveryNotes) {
        deliveryNotes.filter { !it.voided() && !it.isReturnNote() }
    }

    var tripCode by remember { mutableStateOf(existing?.tripCode ?: "VIAJE-%03d".format(existingCount + 1)) }
    var driverName by remember { mutableStateOf(existing?.driverName ?: "") }
    var driverUserId by remember { mutableStateOf(existing?.driverUserId ?: "") }
    var driverWorkerId by remember { mutableStateOf(existing?.driverWorkerId ?: "") }
    var driverLat by remember { mutableStateOf(existing?.driverLat ?: 0.0) }
    var driverLng by remember { mutableStateOf(existing?.driverLng ?: 0.0) }
    var driverLocationAddress by remember { mutableStateOf(existing?.driverLocationAddress ?: "") }
    var driverLocationUpdatedAt by remember { mutableStateOf(existing?.driverLocationUpdatedAt ?: "") }
    var showDriverPicker by remember { mutableStateOf(false) }
    var showUserLinkPicker by remember { mutableStateOf(false) }
    var driverSearch by remember { mutableStateOf("") }
    var vehicleName by remember { mutableStateOf(existing?.vehicleName ?: "") }
    var vehiclePlate by remember { mutableStateOf(existing?.vehiclePlate ?: "") }
    var vehicleInputMode by remember { mutableStateOf(if (companyVehicles.isNotEmpty() && existing == null) "LISTA" else "MANUAL") }
    var isGeocodingDraft by remember { mutableStateOf(false) }

    var originName by remember { mutableStateOf(existing?.originName ?: company.warehouseName.ifBlank { "Almacén Principal" }) }
    var originAddress by remember { mutableStateOf(existing?.originAddress ?: company.fiscalAddress) }
    var originLat by remember { mutableStateOf(existing?.originLat ?: company.latitude) }
    var originLng by remember { mutableStateOf(existing?.originLng ?: company.longitude) }

    val stopsList = remember(existing?.id, initialStops) {
        mutableStateListOf<TransportRouteStop>().apply {
            if (existing != null) addAll(existing.parsedStops())
            else addAll(initialStops)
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

    var purpose by remember(existing?.id, initialPurpose) {
        mutableStateOf(existing?.purpose ?: initialPurpose.ifBlank { "Entrega de materiales" })
    }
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
        availableChoferes.filter { (name, _, label) -> SearchUtils.matchesNormalized(driverSearch, name, label) }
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
        val cleanUrl = url.trim()
        val immediatePt = GeoDistanceHelper.resolveCoordinates(lat, lng, cleanUrl, addr, name)
        val newStopId = "stop_${System.currentTimeMillis()}_${stopsList.size + 1}"
        stopsList.add(
            TransportRouteStop(
                stopId = newStopId,
                order = stopsList.size + 1,
                destinationType = type,
                destinationName = name.trim(),
                address = addr.trim(),
                mapsUrl = cleanUrl,
                latitude = immediatePt.latitude,
                longitude = immediatePt.longitude,
                linkedDeliveryNoteId = safeNoteId,
                linkedDeliveryNoteCode = safeNoteCode,
                status = TransportStopStatus.PENDIENTE.code
            )
        )
        // If user pasted a short Google Maps link (e.g. maps.app.goo.gl) without embedded coords, resolve in background
        if (!immediatePt.hasValidCoords() && cleanUrl.startsWith("http", ignoreCase = true)) {
            scope.launch {
                val resolved = GeoGeocoderService.resolveMapsLinkOrText(cleanUrl, name.trim())
                if (resolved.hasValidCoords()) {
                    val idx = stopsList.indexOfFirst { it.stopId == newStopId }
                    if (idx >= 0) {
                        val curr = stopsList[idx]
                        stopsList[idx] = curr.copy(
                            latitude = resolved.latitude,
                            longitude = resolved.longitude,
                            mapsUrl = resolved.expandedUrl.ifBlank { curr.mapsUrl },
                            address = curr.address.ifBlank { resolved.suggestedAddress }
                        )
                    }
                }
            }
        }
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
                        filteredChoferes.forEach { (name, workerId, label) ->
                            Surface(
                                onClick = {
                                    driverName = name
                                    driverWorkerId = workerId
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
                if (workspaceUsers.isNotEmpty()) {
                    val linkedUserLabel = workspaceUsers.firstOrNull { it.first == driverUserId }?.third
                        ?: if (driverUserId.isNotBlank()) "Usuario vinculado" else "Vincular usuario del sistema (opcional)"
                    ErpSelectorTrigger(
                        label = "Cuenta de usuario del chofer (para salida GPS)",
                        value = linkedUserLabel,
                        leadingIcon = Icons.Rounded.PersonOutline,
                        onClick = { showUserLinkPicker = !showUserLinkPicker },
                        modifier = Modifier.testTag("transport_link_driver_user_button")
                    )
                    if (showUserLinkPicker) {
                        Column(
                            modifier = Modifier.fillMaxWidth().heightIn(max = 140.dp).verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Surface(
                                onClick = {
                                    driverUserId = ""
                                    showUserLinkPicker = false
                                },
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                            ) {
                                Text("Sin vincular a usuario", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(10.dp))
                            }
                            workspaceUsers.forEach { (uid, name, label) ->
                                Surface(
                                    onClick = {
                                        driverUserId = uid
                                        if (driverName.isBlank()) driverName = name
                                        showUserLinkPicker = false
                                    },
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (driverUserId == uid) NavyContainer else MaterialTheme.colorScheme.surface,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                                ) {
                                    Text(label, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(10.dp))
                                }
                            }
                        }
                    }
                }
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "Salida: ${originAddress.ifBlank { originName }}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        FilledTonalButton(
                            enabled = !isFetchingGps,
                            onClick = {
                                onRequestCurrentGps { loc ->
                                    originName = "Mi ubicación GPS actual"
                                    originAddress = loc.address
                                    originLat = loc.latitude
                                    originLng = loc.longitude
                                    driverLat = loc.latitude
                                    driverLng = loc.longitude
                                    driverLocationAddress = loc.address
                                    driverLocationUpdatedAt = loc.timestampIso
                                    onNotify("Dirección de salida actualizada con GPS real.")
                                }
                            },
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("transport_dialog_use_gps_button")
                        ) {
                            if (isFetchingGps) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            } else {
                                Icon(Icons.Rounded.MyLocation, contentDescription = null, modifier = Modifier.size(16.dp))
                            }
                            Spacer(Modifier.width(6.dp))
                            Text("Usar mi ubicación GPS actual como salida")
                        }
                    }
                }
                if (manualBusyDriver != null) {
                    Surface(shape = RoundedCornerShape(8.dp), color = kalpeColors.dangerContainer, modifier = Modifier.fillMaxWidth()) {
                        Text(
                            "Candado chofer: ocupado actualmente en $manualBusyDriver.",
                            style = MaterialTheme.typography.labelSmall,
                            color = kalpeColors.danger,
                            modifier = Modifier.padding(8.dp)
                        )
                    }
                }

                // Fleet Vehicle selector (Lista de Flota desde Mobiliario/Activos vs Manual)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilterChip(
                        selected = vehicleInputMode == "LISTA",
                        onClick = { vehicleInputMode = "LISTA" },
                        label = { Text("Flota Empresa (${companyVehicles.size})") },
                        modifier = Modifier.testTag("transport_vehicle_mode_list")
                    )
                    FilterChip(
                        selected = vehicleInputMode == "MANUAL",
                        onClick = { vehicleInputMode = "MANUAL" },
                        label = { Text("Manual") },
                        modifier = Modifier.testTag("transport_vehicle_mode_manual")
                    )
                }
                if (vehicleInputMode == "LISTA") {
                    if (companyVehicles.isEmpty()) {
                        Text(
                            "Aún no hay vehículos registrados en Mobiliario/Activos Fijos (categoría «Vehículos de Empresa»). Usa Manual o regístralos en Administración.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        Column(
                            modifier = Modifier.fillMaxWidth().heightIn(max = 130.dp).verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            companyVehicles.forEach { veh ->
                                val selectedVeh = vehiclePlate.equals(veh.vehiclePlate, ignoreCase = true) && veh.vehiclePlate.isNotBlank()
                                Surface(
                                    onClick = {
                                        vehicleName = veh.vehicleDisplayTitle()
                                        vehiclePlate = veh.vehiclePlate.uppercase(Locale.ROOT)
                                        if (driverName.isBlank() && veh.defaultDriverName.isNotBlank()) {
                                            driverName = veh.defaultDriverName
                                        }
                                        if (odoStart.isBlank() && veh.currentOdometerKm > 0.0) {
                                            odoStart = veh.currentOdometerKm.toInt().toString()
                                        }
                                    },
                                    shape = RoundedCornerShape(8.dp),
                                    color = if (selectedVeh) kalpeColors.navyContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                    border = BorderStroke(1.dp, if (selectedVeh) NavyPrimary else MaterialTheme.colorScheme.outlineVariant),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.padding(8.dp)) {
                                        Text(
                                            "${veh.vehicleDisplayTitle()} • ${veh.vehiclePlate.ifBlank { veh.assetCode }}",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            listOfNotNull(
                                                veh.vehicleType.ifBlank { null },
                                                veh.defaultDriverName.takeIf { it.isNotBlank() }?.let { "Chofer: $it" },
                                                veh.currentOdometerKm.takeIf { it > 0.0 }?.let { "${it.toInt()} km" }
                                            ).joinToString(" • ").ifBlank { veh.statusEnum().label },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = vehicleName, onValueChange = { vehicleName = it }, label = { Text("Vehículo *") }, singleLine = true, modifier = Modifier.weight(1.2f))
                    OutlinedTextField(value = vehiclePlate, onValueChange = { vehiclePlate = it.uppercase() }, label = { Text("Placa") }, singleLine = true, modifier = Modifier.weight(0.9f))
                }
                if (manualBusyPlate != null) {
                    Surface(shape = RoundedCornerShape(8.dp), color = kalpeColors.dangerContainer, modifier = Modifier.fillMaxWidth()) {
                        Text(
                            "Candado vehículo: placa asignada al viaje activo en $manualBusyPlate.",
                            style = MaterialTheme.typography.labelSmall,
                            color = kalpeColors.danger,
                            modifier = Modifier.padding(8.dp)
                        )
                    }
                }

                HorizontalDivider()
                Text("Paradas de la Ruta (${stopsList.size})", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = kalpeColors.navy)
                if (stopsList.isEmpty()) {
                    Text(
                        "Agrega al menos 1 parada (Cliente, Proveedor, Servicio Especial o Mapa Interactivo).",
                        style = MaterialTheme.typography.bodySmall,
                        color = kalpeColors.warning
                    )
                } else {
                    stopsList.forEachIndexed { idx, stop ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = kalpeColors.navyContainer.copy(alpha = 0.3f),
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
                                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Quitar parada", tint = kalpeColors.danger, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                    val draftMissingGps = stopsList.count { !GeoDistanceHelper.hasValidCoords(it.latitude, it.longitude) }
                    if (draftMissingGps > 0) {
                        FilledTonalButton(
                            enabled = !isGeocodingDraft,
                            onClick = {
                                scope.launch {
                                    isGeocodingDraft = true
                                    var located = 0
                                    for (i in stopsList.indices) {
                                        val s = stopsList[i]
                                        if (!GeoDistanceHelper.hasValidCoords(s.latitude, s.longitude)) {
                                            val q = GeoDistanceHelper.contextualizeAddress(s.address.ifBlank { s.destinationName }, "Venezuela")
                                            val match = GeoGeocoderService.searchPlaces(q, limit = 1, countryBias = "ve").firstOrNull()
                                            if (match != null) {
                                                located++
                                                stopsList[i] = s.copy(
                                                    latitude = match.latitude,
                                                    longitude = match.longitude,
                                                    address = s.address.ifBlank { match.displayName },
                                                    mapsUrl = GeoDistanceHelper.buildGoogleMapsSearchUrl(match.displayName, match.latitude, match.longitude)
                                                )
                                            }
                                        }
                                    }
                                    isGeocodingDraft = false
                                    onNotify(
                                        if (located > 0) "Se ubicaron $located parada(s) con coordenadas reales."
                                        else "No se hallaron coordenadas automáticas; puedes fijar el pin manualmente."
                                    )
                                }
                            },
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                        ) {
                            if (isGeocodingDraft) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            } else {
                                Icon(Icons.Rounded.LocationOn, contentDescription = null, modifier = Modifier.size(16.dp))
                            }
                            Spacer(Modifier.width(6.dp))
                            Text("Ubicar $draftMissingGps parada(s) sin coordenadas")
                        }
                    }
                    Text(
                        text = "Ruta estimada total: ${"%.1f".format(totalMetrics.first)} km • ~${totalMetrics.second} min",
                        style = MonoStyle,
                        color = kalpeColors.slate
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
                                        Icon(Icons.Rounded.Lock, contentDescription = "Nota bloqueada", modifier = Modifier.size(14.dp), tint = kalpeColors.danger)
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
                                            Icon(Icons.Rounded.Add, contentDescription = "Agregar", tint = kalpeColors.navy, modifier = Modifier.size(18.dp))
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
                                            Icon(Icons.Rounded.Add, contentDescription = "Agregar", tint = kalpeColors.navy, modifier = Modifier.size(18.dp))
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
                                            Icon(Icons.Rounded.Add, contentDescription = "Agregar", tint = kalpeColors.navy, modifier = Modifier.size(18.dp))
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
                            requestNonce = requestNonce,
                            driverUserId = driverUserId,
                            driverWorkerId = driverWorkerId,
                            driverLat = driverLat,
                            driverLng = driverLng,
                            driverLocationAddress = driverLocationAddress,
                            driverLocationUpdatedAt = driverLocationUpdatedAt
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
