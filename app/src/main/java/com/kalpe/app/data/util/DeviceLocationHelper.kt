package com.kalpe.app.data.util

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.os.CancellationSignal
import android.os.Looper
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.coroutines.resume

sealed interface DeviceLocationResult {
    data class Success(
        val latitude: Double,
        val longitude: Double,
        val address: String,
        val accuracyMeters: Float,
        val timestampIso: String
    ) : DeviceLocationResult

    data object PermissionDenied : DeviceLocationResult
    data object LocationDisabled : DeviceLocationResult
    data class Unavailable(val reason: String) : DeviceLocationResult
}

/**
 * Foreground-only Android location helper using real GPS / Network LocationManager
 * (no background tracking, no simulated/mocked coordinates).
 */
object DeviceLocationHelper {

    fun hasLocationPermission(context: Context): Boolean {
        val fine = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        return fine || coarse
    }

    fun isLocationEnabled(context: Context): Boolean {
        val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return false
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                lm.isLocationEnabled
            } else {
                lm.isProviderEnabled(LocationManager.GPS_PROVIDER) ||
                    lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER)
            }
        }.getOrDefault(false)
    }

    @SuppressLint("MissingPermission")
    suspend fun fetchCurrentLocation(
        context: Context,
        timeoutMs: Long = 10_000L
    ): DeviceLocationResult {
        if (!hasLocationPermission(context)) {
            return DeviceLocationResult.PermissionDenied
        }
        val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
            ?: return DeviceLocationResult.Unavailable("El dispositivo no expone un servicio de ubicación GPS.")
        if (!isLocationEnabled(context)) {
            return DeviceLocationResult.LocationDisabled
        }

        val hasFine = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED

        val enabledProviders = buildList {
            if (hasFine && runCatching { lm.isProviderEnabled(LocationManager.GPS_PROVIDER) }.getOrDefault(false)) {
                add(LocationManager.GPS_PROVIDER)
            }
            if (runCatching { lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER) }.getOrDefault(false)) {
                add(LocationManager.NETWORK_PROVIDER)
            }
            if (isEmpty() && runCatching { lm.isProviderEnabled(LocationManager.PASSIVE_PROVIDER) }.getOrDefault(false)) {
                add(LocationManager.PASSIVE_PROVIDER)
            }
        }
        if (enabledProviders.isEmpty()) {
            return DeviceLocationResult.LocationDisabled
        }

        // 1. Try fresh real location fix (bounded by timeout)
        val freshLocation: Location? = withTimeoutOrNull(timeoutMs) {
            for (provider in enabledProviders) {
                val loc = requestSingleFix(context, lm, provider)
                if (loc != null && GeoDistanceHelper.hasValidCoords(loc.latitude, loc.longitude)) {
                    return@withTimeoutOrNull loc
                }
            }
            null
        }

        // 2. Fallback to best recent last-known real fix (not older than 30 minutes if possible)
        val bestLocation = freshLocation ?: enabledProviders
            .mapNotNull { provider -> runCatching { lm.getLastKnownLocation(provider) }.getOrNull() }
            .filter { GeoDistanceHelper.hasValidCoords(it.latitude, it.longitude) }
            .minByOrNull { loc ->
                val agePenalty = ((System.currentTimeMillis() - loc.time).coerceAtLeast(0L) / 60_000f) * 20f
                loc.accuracy + agePenalty
            }

        if (bestLocation == null || !GeoDistanceHelper.hasValidCoords(bestLocation.latitude, bestLocation.longitude)) {
            return DeviceLocationResult.Unavailable(
                "No se obtuvo señal GPS aún. Sal a un área con mejor cobertura o activa ubicación de alta precisión."
            )
        }

        val resolvedAddress = resolveAddressForCoords(context, bestLocation.latitude, bestLocation.longitude)
        val isoNow = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date())
        return DeviceLocationResult.Success(
            latitude = bestLocation.latitude,
            longitude = bestLocation.longitude,
            address = resolvedAddress,
            accuracyMeters = bestLocation.accuracy,
            timestampIso = isoNow
        )
    }

    /**
     * Streams live foreground GPS / Network location updates while actively collected.
     * Throttles reverse-geocoding requests by distance (60m) and time (25s).
     */
    @SuppressLint("MissingPermission")
    fun observeLocationUpdates(
        context: Context,
        minTimeMs: Long = 8_000L,
        minDistanceMeters: Float = 12f
    ): Flow<DeviceLocationResult> = flow {
        val appContext = context.applicationContext
        if (!hasLocationPermission(appContext)) {
            emit(DeviceLocationResult.PermissionDenied)
            return@flow
        }
        val lm = appContext.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
        if (lm == null) {
            emit(DeviceLocationResult.Unavailable("El dispositivo no expone un servicio de ubicación GPS."))
            return@flow
        }
        if (!isLocationEnabled(appContext)) {
            emit(DeviceLocationResult.LocationDisabled)
            return@flow
        }

        val initial = fetchCurrentLocation(appContext, timeoutMs = 4_500L)
        if (initial is DeviceLocationResult.PermissionDenied || initial is DeviceLocationResult.LocationDisabled) {
            emit(initial)
            return@flow
        }
        if (initial is DeviceLocationResult.Success) {
            emit(initial)
        }

        var lastGeocodeLat = (initial as? DeviceLocationResult.Success)?.latitude ?: 0.0
        var lastGeocodeLng = (initial as? DeviceLocationResult.Success)?.longitude ?: 0.0
        var lastGeocodeAtMs = if (initial is DeviceLocationResult.Success) System.currentTimeMillis() else 0L
        var lastAddress = (initial as? DeviceLocationResult.Success)?.address.orEmpty()

        val updates = callbackFlow<Location> {
            val hasFine = ContextCompat.checkSelfPermission(
                appContext,
                Manifest.permission.ACCESS_FINE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED
            val providers = buildList {
                if (hasFine && runCatching { lm.isProviderEnabled(LocationManager.GPS_PROVIDER) }.getOrDefault(false)) {
                    add(LocationManager.GPS_PROVIDER)
                }
                if (runCatching { lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER) }.getOrDefault(false)) {
                    add(LocationManager.NETWORK_PROVIDER)
                }
                if (isEmpty() && runCatching { lm.isProviderEnabled(LocationManager.PASSIVE_PROVIDER) }.getOrDefault(false)) {
                    add(LocationManager.PASSIVE_PROVIDER)
                }
            }
            if (providers.isEmpty()) {
                close()
                return@callbackFlow
            }
            val listener = object : LocationListener {
                override fun onLocationChanged(location: Location) {
                    if (GeoDistanceHelper.hasValidCoords(location.latitude, location.longitude)) {
                        trySend(location)
                    }
                }
                @Deprecated("Deprecated in Java")
                override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit
                override fun onProviderEnabled(provider: String) = Unit
                override fun onProviderDisabled(provider: String) = Unit
            }
            providers.forEach { provider ->
                runCatching {
                    lm.requestLocationUpdates(
                        provider,
                        minTimeMs,
                        minDistanceMeters,
                        listener,
                        Looper.getMainLooper()
                    )
                }
            }
            awaitClose {
                runCatching { lm.removeUpdates(listener) }
            }
        }.conflate()

        updates.collect { loc ->
            val nowMs = System.currentTimeMillis()
            val distanceArray = FloatArray(1)
            val movedMeters = if (lastGeocodeAtMs > 0L) {
                Location.distanceBetween(lastGeocodeLat, lastGeocodeLng, loc.latitude, loc.longitude, distanceArray)
                distanceArray[0]
            } else {
                Float.MAX_VALUE
            }
            val shouldGeocode = lastAddress.isBlank() || movedMeters >= 60f || (nowMs - lastGeocodeAtMs) >= 25_000L
            if (shouldGeocode) {
                val resolved = resolveAddressForCoords(appContext, loc.latitude, loc.longitude)
                lastAddress = resolved
                lastGeocodeLat = loc.latitude
                lastGeocodeLng = loc.longitude
                lastGeocodeAtMs = nowMs
            }
            val effectiveAddr = lastAddress.ifBlank {
                String.format(Locale.US, "GPS %.5f, %.5f", loc.latitude, loc.longitude)
            }
            val isoNow = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date())
            emit(
                DeviceLocationResult.Success(
                    latitude = loc.latitude,
                    longitude = loc.longitude,
                    address = effectiveAddr,
                    accuracyMeters = loc.accuracy,
                    timestampIso = isoNow
                )
            )
        }
    }

    @SuppressLint("MissingPermission")
    private suspend fun requestSingleFix(
        context: Context,
        lm: LocationManager,
        provider: String
    ): Location? = suspendCancellableCoroutine { cont ->
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val signal = CancellationSignal()
            cont.invokeOnCancellation { signal.cancel() }
            runCatching {
                lm.getCurrentLocation(
                    provider,
                    signal,
                    ContextCompat.getMainExecutor(context)
                ) { location ->
                    if (cont.isActive) cont.resume(location)
                }
            }.onFailure {
                if (cont.isActive) cont.resume(null)
            }
        } else {
            val listener = object : LocationListener {
                override fun onLocationChanged(location: Location) {
                    runCatching { lm.removeUpdates(this) }
                    if (cont.isActive) cont.resume(location)
                }
                @Deprecated("Deprecated in Java")
                override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit
                override fun onProviderEnabled(provider: String) = Unit
                override fun onProviderDisabled(provider: String) {
                    runCatching { lm.removeUpdates(this) }
                    if (cont.isActive) cont.resume(null)
                }
            }
            cont.invokeOnCancellation { runCatching { lm.removeUpdates(listener) } }
            runCatching {
                @Suppress("DEPRECATION")
                lm.requestSingleUpdate(provider, listener, Looper.getMainLooper())
            }.onFailure {
                if (cont.isActive) cont.resume(null)
            }
        }
    }

    private suspend fun resolveAddressForCoords(
        context: Context,
        lat: Double,
        lng: Double
    ): String = withContext(Dispatchers.IO) {
        // Prefer Nominatim Spanish full street address, fallback to Android Geocoder, then formatted coords
        val nom = GeoGeocoderService.reverseGeocode(lat, lng).trim()
        if (nom.isNotBlank()) return@withContext nom

        val androidAddr = runCatching {
            if (Geocoder.isPresent()) {
                val geocoder = Geocoder(context, Locale("es", "VE"))
                @Suppress("DEPRECATION")
                geocoder.getFromLocation(lat, lng, 1)
                    ?.firstOrNull()
                    ?.getAddressLine(0)
                    ?.trim()
                    .orEmpty()
            } else ""
        }.getOrDefault("")
        if (androidAddr.isNotBlank()) return@withContext androidAddr

        String.format(Locale.US, "GPS %.5f, %.5f", lat, lng)
    }
}
