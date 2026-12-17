package com.example.data.util

import android.content.Context
import android.content.Intent
import android.net.Uri
import java.net.URLEncoder
import java.util.Locale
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
)

data class RouteMetrics(
    val distanceKm: Double,
    val estimatedMinutes: Int,
    val origin: GeoPoint,
    val destination: GeoPoint
)

/**
 * Pure-Kotlin geographic helper for Venezuelan metropolitan & industrial corridors
 * (Caracas, Miranda, Guarenas-Guatire, Los Teques, La Trinidad, Boleíta, Petare, Valencia, Maracay, etc.)
 * plus Google Maps URI parsing, Haversine road-factor distance/ETA calculation, and native Google Maps intents.
 */
object GeoDistanceHelper {

    // Base Sede MANSERCA (Caracas - La Urbina / Petare / Miranda corridor)
    val DEFAULT_BASE_POINT = GeoPoint(10.4892, -66.8035, "Sede Principal / Almacén")

    private val KNOWN_ZONES: List<Pair<String, GeoPoint>> = listOf(
        "GUARENAS" to GeoPoint(10.4697, -66.6126, "Guarenas"),
        "GUATIRE" to GeoPoint(10.4741, -66.5425, "Guatire"),
        "LOS TEQUES" to GeoPoint(10.3445, -67.0433, "Los Teques"),
        "LA TRINIDAD" to GeoPoint(10.4316, -66.8669, "La Trinidad"),
        "BARUTA" to GeoPoint(10.4342, -66.8758, "Baruta"),
        "EL HATILLO" to GeoPoint(10.4242, -66.8260, "El Hatillo"),
        "LA URBINA" to GeoPoint(10.4892, -66.8035, "La Urbina"),
        "BOLEITA" to GeoPoint(10.4958, -66.8211, "Boleíta"),
        "PETARE" to GeoPoint(10.4770, -66.8080, "Petare"),
        "MIRANDA" to GeoPoint(10.4860, -66.8140, "Miranda"),
        "LOS RUICES" to GeoPoint(10.4857, -66.8295, "Los Ruices"),
        "CHACAO" to GeoPoint(10.4959, -66.8536, "Chacao"),
        "ALTAMIRA" to GeoPoint(10.4962, -66.8484, "Altamira"),
        "LAS MERCEDES" to GeoPoint(10.4806, -66.8576, "Las Mercedes"),
        "CHUAO" to GeoPoint(10.4848, -66.8442, "Chuao"),
        "EL ROSAL" to GeoPoint(10.4906, -66.8630, "El Rosal"),
        "BELLO MONTE" to GeoPoint(10.4883, -66.8768, "Bello Monte"),
        "SABANA GRANDE" to GeoPoint(10.4932, -66.8772, "Sabana Grande"),
        "PLAZA VENEZUELA" to GeoPoint(10.4969, -66.8837, "Plaza Venezuela"),
        "EL PARAISO" to GeoPoint(10.4852, -66.9325, "El Paraíso"),
        "LA YAGUARA" to GeoPoint(10.4820, -66.9600, "La Yaguara"),
        "CATIA" to GeoPoint(10.5145, -66.9437, "Catia"),
        "ANTIMANO" to GeoPoint(10.4651, -66.9825, "Antímano"),
        "CARICUAO" to GeoPoint(10.4310, -66.9806, "Caricuao"),
        "VALLE" to GeoPoint(10.4535, -66.9056, "El Valle"),
        "COCHE" to GeoPoint(10.4408, -66.9222, "Coche"),
        "SAN ANTONIO" to GeoPoint(10.3712, -66.9565, "San Antonio de los Altos"),
        "CARRIZAL" to GeoPoint(10.3502, -66.9896, "Carrizal"),
        "LA GUAIRA" to GeoPoint(10.5990, -66.9332, "La Guaira"),
        "MAIQUETIA" to GeoPoint(10.5960, -66.9566, "Maiquetía"),
        "CHARALLAVE" to GeoPoint(10.2425, -66.8573, "Charallave"),
        "CUA" to GeoPoint(10.1617, -66.8856, "Cúa"),
        "MARACAY" to GeoPoint(10.2469, -67.5958, "Maracay"),
        "VALENCIA" to GeoPoint(10.1620, -68.0077, "Valencia"),
        "TURMERO" to GeoPoint(10.2286, -67.4742, "Turmero"),
        "CAGUA" to GeoPoint(10.1863, -67.4594, "Cagua"),
        "CARACAS" to GeoPoint(10.4806, -66.9036, "Caracas"),
        "MANSERCA" to DEFAULT_BASE_POINT,
        "MISAEL" to GeoPoint(10.4865, -66.8165, "Taller La Miranda - Misael"),
        "BIMBO" to GeoPoint(10.4697, -66.6126, "Bimbo Guarenas"),
        "XEROX" to GeoPoint(10.3445, -67.0433, "Xerox Los Teques"),
        "CENCOZOTTI" to GeoPoint(10.4316, -66.8669, "Cencozotti La Trinidad"),
        "FARMA" to GeoPoint(10.4932, -66.8260, "Farma Caracas"),
        "LA SANTE" to GeoPoint(10.4888, -66.8190, "La Santé"),
        "PASTAS CAPRI" to GeoPoint(10.4812, -66.9560, "Pastas Capri"),
        "COLEGIO INTERNACIONAL" to GeoPoint(10.4354, -66.8721, "Colegio Internacional")
    )

    private val COORD_REGEX = Regex("(-?\\d{1,2}\\.\\d{3,})\\s*,\\s*(-?\\d{1,3}\\.\\d{3,})")

    fun parseCoordinatesFromMapsUrl(urlOrText: String): GeoPoint? {
        if (urlOrText.isBlank()) return null
        val match = COORD_REGEX.find(urlOrText) ?: return null
        val lat = match.groupValues[1].toDoubleOrNull() ?: return null
        val lng = match.groupValues[2].toDoubleOrNull() ?: return null
        if (lat in -90.0..90.0 && lng in -180.0..180.0) {
            return GeoPoint(lat, lng)
        }
        return null
    }

    fun resolveCoordinates(
        explicitLat: Double = 0.0,
        explicitLng: Double = 0.0,
        mapsUrl: String = "",
        address: String = "",
        name: String = ""
    ): GeoPoint {
        if (explicitLat != 0.0 || explicitLng != 0.0) {
            return GeoPoint(explicitLat, explicitLng, name.ifBlank { address })
        }
        parseCoordinatesFromMapsUrl(mapsUrl)?.let {
            return it.copy(label = name.ifBlank { address })
        }
        parseCoordinatesFromMapsUrl(address)?.let {
            return it.copy(label = name.ifBlank { address })
        }
        val combined = "$name $address $mapsUrl".uppercase(Locale.ROOT)
        for ((key, pt) in KNOWN_ZONES) {
            if (combined.contains(key)) {
                return pt.copy(label = name.ifBlank { pt.label })
            }
        }
        // Deterministic slight offset around Caracas so distinct unknown addresses don't stack on top of origin
        val hash = combined.hashCode()
        val latOffset = ((hash and 0xFF) - 128) * 0.00045
        val lngOffset = (((hash shr 8) and 0xFF) - 128) * 0.00045
        return GeoPoint(
            latitude = (DEFAULT_BASE_POINT.latitude + latOffset).coerceIn(-90.0, 90.0),
            longitude = (DEFAULT_BASE_POINT.longitude + lngOffset).coerceIn(-180.0, 180.0),
            label = name.ifBlank { address.ifBlank { "Ubicación" } }
        )
    }

    /**
     * Haversine distance multiplied by 1.28 urban road-winding factor, plus realistic Caracas/Miranda ETA.
     */
    fun calculateRoute(origin: GeoPoint, destination: GeoPoint): RouteMetrics {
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

    fun buildGoogleMapsSearchUrl(address: String, lat: Double = 0.0, lng: Double = 0.0): String {
        return if (lat != 0.0 || lng != 0.0) {
            "https://www.google.com/maps/search/?api=1&query=$lat,$lng"
        } else {
            val encoded = URLEncoder.encode(address.trim().ifBlank { "Caracas Venezuela" }, "UTF-8")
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
        travelMode: String = "driving"
    ): String {
        val originParam = if (originLat != 0.0 || originLng != 0.0) {
            "$originLat,$originLng"
        } else {
            URLEncoder.encode(originAddress.ifBlank { "La Urbina, Caracas, Venezuela" }, "UTF-8")
        }
        val destParam = when {
            destLat != 0.0 || destLng != 0.0 -> "$destLat,$destLng"
            destAddress.isNotBlank() -> URLEncoder.encode(destAddress, "UTF-8")
            else -> URLEncoder.encode("Caracas, Venezuela", "UTF-8")
        }
        val mode = travelMode.trim().ifBlank { "driving" }
        return "https://www.google.com/maps/dir/?api=1&origin=$originParam&destination=$destParam&travelmode=$mode"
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
        travelMode: String = "driving"
    ) {
        val url = buildGoogleMapsDirectionsUrl(
            originAddress = originAddress,
            originLat = originLat,
            originLng = originLng,
            destAddress = destAddress,
            destMapsUrl = destMapsUrl,
            destLat = destLat,
            destLng = destLng,
            travelMode = travelMode
        )
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }

    fun openGoogleMapsLocation(context: Context, mapsUrl: String, address: String, lat: Double = 0.0, lng: Double = 0.0) {
        val target = mapsUrl.trim().takeIf { it.startsWith("http", ignoreCase = true) }
            ?: buildGoogleMapsSearchUrl(address, lat, lng)
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(target)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }
}
