package com.kalpe.app.data.util

import android.content.Context
import android.content.Intent
import android.net.Uri
import java.net.URLEncoder
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

data class GeoPoint(
    val latitude: Double,
    val longitude: Double,
    val label: String = ""
) {
    fun hasValidCoords(): Boolean = GeoDistanceHelper.hasValidCoords(latitude, longitude)
}

data class RouteMetrics(
    val distanceKm: Double,
    val estimatedMinutes: Int,
    val origin: GeoPoint,
    val destination: GeoPoint
) {
    fun hasDistanceEstimate(): Boolean = distanceKm > 0.0 && origin.hasValidCoords() && destination.hasValidCoords()
}

/**
 * Geographic helper for Google Maps URL parsing, exact-coordinate Haversine distance/ETA
 * calculation (never fabricates fake coordinates from zone keywords or hashes), and native
 * Google Maps navigation intents.
 */
object GeoDistanceHelper {

    private val COORD_REGEX = Regex("(-?\\d{1,2}\\.\\d{3,})\\s*(?:,|%2C)\\s*(-?\\d{1,3}\\.\\d{3,})", RegexOption.IGNORE_CASE)
    private val AT_COORD_REGEX = Regex("@(-?\\d{1,2}\\.\\d{3,}),(-?\\d{1,3}\\.\\d{3,})")
    private val QUERY_COORD_REGEX = Regex("(?:[?&](?:q|query|ll|center|daddr)=)(-?\\d{1,2}\\.\\d{3,})(?:,|%2C|\\+)(-?\\d{1,3}\\.\\d{3,})", RegexOption.IGNORE_CASE)
    private val PROTO_3D4D_REGEX = Regex("!3d(-?\\d{1,2}\\.\\d{3,})!4d(-?\\d{1,3}\\.\\d{3,})")

    fun hasValidCoords(lat: Double, lng: Double): Boolean =
        (lat != 0.0 || lng != 0.0) && lat in -90.0..90.0 && lng in -180.0..180.0

    fun parseCoordinatesFromMapsUrl(urlOrText: String): GeoPoint? {
        if (urlOrText.isBlank()) return null
        val decoded = runCatching { java.net.URLDecoder.decode(urlOrText, "UTF-8") }.getOrDefault(urlOrText)
        val candidates = listOf(PROTO_3D4D_REGEX, QUERY_COORD_REGEX, AT_COORD_REGEX, COORD_REGEX)
        for (regex in candidates) {
            val match = regex.find(decoded) ?: regex.find(urlOrText) ?: continue
            val lat = match.groupValues[1].toDoubleOrNull() ?: continue
            val lng = match.groupValues[2].toDoubleOrNull() ?: continue
            if (hasValidCoords(lat, lng)) {
                return GeoPoint(lat, lng)
            }
        }
        return null
    }

    /**
     * Resolves coordinates ONLY from explicit numeric coordinates or coordinates embedded in a
     * Google Maps URL / address string. Returns (0.0, 0.0) if no exact coordinates exist so
     * callers fall back to opening the real Google Maps URL or full written address.
     */
    fun resolveCoordinates(
        explicitLat: Double = 0.0,
        explicitLng: Double = 0.0,
        mapsUrl: String = "",
        address: String = "",
        name: String = ""
    ): GeoPoint {
        val label = name.ifBlank { address.ifBlank { "Ubicación" } }
        // If mapsUrl contains an explicit pin (!3d!4d or q=lat,lng), honor it when explicitLat/Lng are empty or when URL pin differs
        val urlCoords = parseCoordinatesFromMapsUrl(mapsUrl)
        if (hasValidCoords(explicitLat, explicitLng)) {
            return GeoPoint(explicitLat, explicitLng, label)
        }
        if (urlCoords != null) {
            return urlCoords.copy(label = label)
        }
        parseCoordinatesFromMapsUrl(address)?.let {
            return it.copy(label = label)
        }
        return GeoPoint(0.0, 0.0, label)
    }

    /**
     * Haversine distance multiplied by 1.28 urban road-winding factor when BOTH endpoints have real
     * coordinates. Returns 0 km / 0 min when either endpoint lacks GPS coordinates.
     */
    fun calculateRoute(origin: GeoPoint, destination: GeoPoint): RouteMetrics {
        if (!origin.hasValidCoords() || !destination.hasValidCoords()) {
            return RouteMetrics(
                distanceKm = 0.0,
                estimatedMinutes = 0,
                origin = origin,
                destination = destination
            )
        }
        val earthRadiusKm = 6371.0
        val dLat = Math.toRadians(destination.latitude - origin.latitude)
        val dLon = Math.toRadians(destination.longitude - origin.longitude)
        val a = sin(dLat / 2).pow(2) +
            cos(Math.toRadians(origin.latitude)) *
            cos(Math.toRadians(destination.latitude)) *
            sin(dLon / 2).pow(2)
        val c = 2 * asin(sqrt(a.coerceIn(0.0, 1.0)))
        val straightKm = earthRadiusKm * c
        val roadKm = if (straightKm < 0.15) 0.5 else (straightKm * 1.28)
        val avgSpeedKmH = if (roadKm > 20.0) 44.0 else 28.0
        val minutes = ((roadKm / avgSpeedKmH) * 60.0).roundToInt().coerceAtLeast(4)
        val roundedKm = (roadKm * 10.0).roundToInt() / 10.0
        return RouteMetrics(
            distanceKm = roundedKm,
            estimatedMinutes = minutes,
            origin = origin,
            destination = destination
        )
    }

    internal fun encodeQueryComponent(raw: String): String =
        URLEncoder.encode(raw.trim(), "UTF-8")
            .replace("+", "%20")
            .replace("%7E", "~")

    /**
     * Appends country/city context to bare stop names (e.g., "EPA", "EL GAMA", "FARMATODO")
     * when coordinates are missing so Google Maps resolves them locally instead of jumping abroad.
     */
    fun contextualizeAddress(rawAddress: String, fallbackRegion: String = "Venezuela"): String {
        val clean = rawAddress.replace(Regex("[\\r\\n\\t]+"), " ").replace(Regex("\\s{2,}"), " ").trim()
        if (clean.isBlank()) return fallbackRegion.trim().ifBlank { "Venezuela" }
        val region = fallbackRegion.trim().ifBlank { "Venezuela" }
        val lower = clean.lowercase()
        val hasCountry = lower.contains("venezuela") || lower.contains(", ve") || lower.endsWith(" ve")
        val hasRegion = lower.contains(region.lowercase())
        return if (hasCountry || hasRegion) clean else "$clean, $region"
    }

    private fun launchMapsUrl(context: Context, url: String): Boolean {
        val uri = Uri.parse(url)
        val mapsAppIntent = Intent(Intent.ACTION_VIEW, uri).apply {
            setPackage("com.google.android.apps.maps")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val openedInApp = runCatching {
            context.startActivity(mapsAppIntent)
            true
        }.getOrDefault(false)
        if (openedInApp) return true
        val fallbackIntent = Intent(Intent.ACTION_VIEW, uri).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(fallbackIntent)
            true
        }.getOrDefault(false)
    }

    fun buildGoogleMapsSearchUrl(address: String, lat: Double = 0.0, lng: Double = 0.0): String {
        return if (hasValidCoords(lat, lng)) {
            "https://www.google.com/maps/search/?api=1&query=$lat,$lng"
        } else {
            val encoded = encodeQueryComponent(contextualizeAddress(address))
            "https://www.google.com/maps/search/?api=1&query=$encoded"
        }
    }

    fun buildGoogleMapsDirectionsUrl(
        originAddress: String,
        originLat: Double,
        originLng: Double,
        destAddress: String,
        destMapsUrl: String,
        destLat: Double,
        destLng: Double,
        travelMode: String = "driving",
        fallbackRegion: String = "Venezuela",
        useMyLocationFallback: Boolean = false,
        navigateAction: Boolean = false
    ): String {
        val resolvedDestPt = resolveCoordinates(
            explicitLat = destLat,
            explicitLng = destLng,
            mapsUrl = destMapsUrl,
            address = destAddress
        )
        val resolvedOriginPt = resolveCoordinates(
            explicitLat = originLat,
            explicitLng = originLng,
            address = originAddress
        )
        val cleanOriginAddr = originAddress.trim()
        val originParam = when {
            resolvedOriginPt.hasValidCoords() -> "${resolvedOriginPt.latitude},${resolvedOriginPt.longitude}"
            useMyLocationFallback -> "My%20Location"
            cleanOriginAddr.isNotBlank() -> encodeQueryComponent(contextualizeAddress(cleanOriginAddr, fallbackRegion))
            else -> null
        }
        val cleanDestAddr = destAddress.trim()
        val destParam = when {
            resolvedDestPt.hasValidCoords() -> "${resolvedDestPt.latitude},${resolvedDestPt.longitude}"
            cleanDestAddr.isNotBlank() -> encodeQueryComponent(contextualizeAddress(cleanDestAddr, fallbackRegion))
            else -> encodeQueryComponent(fallbackRegion.ifBlank { "Venezuela" })
        }
        val mode = travelMode.trim().ifBlank { "driving" }
        return buildString {
            append("https://www.google.com/maps/dir/?api=1")
            if (originParam != null) append("&origin=").append(originParam)
            append("&destination=").append(destParam)
            append("&travelmode=").append(mode)
            if (navigateAction) append("&dir_action=navigate")
        }
    }

    fun openGoogleMapsDirections(
        context: Context,
        originAddress: String,
        originLat: Double,
        originLng: Double,
        destAddress: String,
        destMapsUrl: String,
        destLat: Double,
        destLng: Double,
        travelMode: String = "driving",
        fallbackRegion: String = "Venezuela",
        useMyLocationFallback: Boolean = false,
        navigateAction: Boolean = false
    ): Boolean {
        val resolvedDestPt = resolveCoordinates(
            explicitLat = destLat,
            explicitLng = destLng,
            mapsUrl = destMapsUrl,
            address = destAddress
        )
        // If no exact coordinates exist yet, but a direct Google Maps link was provided (e.g. maps.app.goo.gl),
        // open the Google Maps link directly instead of guessing from a written address that could jump elsewhere.
        val cleanLink = destMapsUrl.trim()
        if (!resolvedDestPt.hasValidCoords() &&
            (cleanLink.startsWith("https://", ignoreCase = true) || cleanLink.startsWith("http://", ignoreCase = true)) &&
            (cleanLink.contains("maps", ignoreCase = true) || cleanLink.contains("goo.gl", ignoreCase = true) || cleanLink.contains("g.co", ignoreCase = true))
        ) {
            return launchMapsUrl(context, cleanLink)
        }
        val url = buildGoogleMapsDirectionsUrl(
            originAddress = originAddress,
            originLat = originLat,
            originLng = originLng,
            destAddress = destAddress,
            destMapsUrl = destMapsUrl,
            destLat = destLat,
            destLng = destLng,
            travelMode = travelMode,
            fallbackRegion = fallbackRegion,
            useMyLocationFallback = useMyLocationFallback,
            navigateAction = navigateAction
        )
        return launchMapsUrl(context, url)
    }

    fun openGoogleMapsLocation(
        context: Context,
        mapsUrl: String,
        address: String,
        lat: Double = 0.0,
        lng: Double = 0.0
    ): Boolean {
        val trimmed = mapsUrl.trim()
        val parsed = resolveCoordinates(lat, lng, trimmed, address)
        val target = when {
            trimmed.startsWith("http://", ignoreCase = true) ||
                trimmed.startsWith("https://", ignoreCase = true) ||
                trimmed.startsWith("geo:", ignoreCase = true) -> trimmed
            parsed.hasValidCoords() -> buildGoogleMapsSearchUrl(address, parsed.latitude, parsed.longitude)
            else -> buildGoogleMapsSearchUrl(address, lat, lng)
        }
        return launchMapsUrl(context, target)
    }

    fun buildGoogleMapsMultiStopDirectionsUrl(
        origin: GeoPoint,
        originAddress: String,
        orderedStops: List<GeoPoint>,
        stopAddresses: List<String> = emptyList(),
        travelMode: String = "driving",
        fallbackRegion: String = "Venezuela",
        useMyLocationFallback: Boolean = false,
        navigateAction: Boolean = false
    ): String {
        val originParam = when {
            origin.hasValidCoords() -> "${origin.latitude},${origin.longitude}"
            useMyLocationFallback -> "My%20Location"
            originAddress.isNotBlank() -> encodeQueryComponent(contextualizeAddress(originAddress, fallbackRegion))
            else -> null
        }
        val targets = orderedStops.mapIndexed { idx, pt ->
            val fallbackAddr = stopAddresses.getOrNull(idx).orEmpty().ifBlank { pt.label }
            if (pt.hasValidCoords()) "${pt.latitude},${pt.longitude}"
            else encodeQueryComponent(contextualizeAddress(fallbackAddr, fallbackRegion))
        }
        if (targets.isEmpty()) {
            return buildGoogleMapsSearchUrl(originAddress, origin.latitude, origin.longitude)
        }
        val destinationParam = targets.last()
        // Google Maps mobile URLs reliably plot up to 9 intermediate waypoints + 1 final destination
        val rawWaypoints = targets.dropLast(1)
        val cappedWaypoints = if (rawWaypoints.size > 9) rawWaypoints.take(9) else rawWaypoints
        val waypoints = cappedWaypoints.joinToString("%7C")
        val mode = travelMode.trim().ifBlank { "driving" }
        return buildString {
            append("https://www.google.com/maps/dir/?api=1")
            if (originParam != null) append("&origin=").append(originParam)
            append("&destination=").append(destinationParam)
            if (waypoints.isNotBlank()) append("&waypoints=").append(waypoints)
            append("&travelmode=").append(mode)
            if (navigateAction) append("&dir_action=navigate")
        }
    }

    fun openGoogleMapsMultiStopDirections(
        context: Context,
        origin: GeoPoint,
        originAddress: String,
        orderedStops: List<GeoPoint>,
        stopAddresses: List<String> = emptyList(),
        travelMode: String = "driving",
        fallbackRegion: String = "Venezuela",
        useMyLocationFallback: Boolean = false,
        navigateAction: Boolean = false
    ): Boolean {
        val url = buildGoogleMapsMultiStopDirectionsUrl(
            origin = origin,
            originAddress = originAddress,
            orderedStops = orderedStops,
            stopAddresses = stopAddresses,
            travelMode = travelMode,
            fallbackRegion = fallbackRegion,
            useMyLocationFallback = useMyLocationFallback,
            navigateAction = navigateAction
        )
        return launchMapsUrl(context, url)
    }
}
