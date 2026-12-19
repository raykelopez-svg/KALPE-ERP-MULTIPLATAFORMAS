package com.kalpe.app.data.util

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

data class GeocodedPlace(
    val displayName: String,
    val latitude: Double,
    val longitude: Double
)

data class ResolvedMapsLink(
    val expandedUrl: String,
    val latitude: Double,
    val longitude: Double,
    val suggestedAddress: String = ""
) {
    fun hasValidCoords(): Boolean = GeoDistanceHelper.hasValidCoords(latitude, longitude)
}

/**
 * Asynchronous geocoding and Google Maps short-link expansion service powered by OkHttp +
 * Nominatim (OSM) with tolerant multi-pass address lookup and Photon fallback.
 * Requires no paid API key.
 */
object GeoGeocoderService {

    private const val USER_AGENT = "Kalpe-Android/1.0 (Android ERP Logistics; contact=support@kalpe.app)"
    private const val NOMINATIM_BASE = "https://nominatim.openstreetmap.org"
    private const val PHOTON_BASE = "https://photon.komoot.io/api"

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .followRedirects(true)
            .followSslRedirects(true)
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .build()
    }

    private val noRedirectClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .followRedirects(false)
            .followSslRedirects(false)
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .build()
    }

    private val HTML_COORD_REGEXES = listOf(
        Regex("""!3d(-?\d{1,2}\.\d{4,})!4d(-?\d{1,3}\.\d{4,})"""),
        Regex("""(?:center=|ll=|@|q=)(-?\d{1,2}\.\d{4,})(?:,|%2C)(-?\d{1,3}\.\d{4,})""", RegexOption.IGNORE_CASE),
        Regex("""\[null,null,(-?\d{1,2}\.\d{4,}),(-?\d{1,3}\.\d{4,})\]"""),
        Regex(""""lat"\s*:\s*(-?\d{1,2}\.\d{4,})\s*,\s*"lng"\s*:\s*(-?\d{1,3}\.\d{4,})""", RegexOption.IGNORE_CASE)
    )
    private val META_OG_TITLE_REGEX = Regex(
        """<meta[^>]*property=["']og:title["'][^>]*content=["']([^"']+)["']""",
        RegexOption.IGNORE_CASE
    )
    private val HTML_TITLE_REGEX = Regex(
        """<title>([^<]+)</title>""",
        RegexOption.IGNORE_CASE
    )

    /**
     * Tolerant place search:
     * 1. Queries Nominatim with optional country/region bias (defaults to Venezuela "ve", pass "" for global).
     * 2. If exact street/building text returns empty, retries with progressively simplified tokens.
     * 3. Falls back to Photon (OSM) if Nominatim returns empty or rate-limits.
     */
    suspend fun searchPlaces(
        query: String,
        limit: Int = 6,
        countryBias: String = "ve"
    ): List<GeocodedPlace> = withContext(Dispatchers.IO) {
        val clean = query.trim()
        if (clean.length < 2) return@withContext emptyList()

        // If user typed coordinates directly in search bar, return them immediately
        GeoDistanceHelper.parseCoordinatesFromMapsUrl(clean)?.let { pt ->
            val rev = reverseGeocode(pt.latitude, pt.longitude)
            return@withContext listOf(
                GeocodedPlace(
                    displayName = rev.ifBlank { String.format(java.util.Locale.US, "%.6f, %.6f", pt.latitude, pt.longitude) },
                    latitude = pt.latitude,
                    longitude = pt.longitude
                )
            )
        }

        val candidates = buildTolerantQueries(clean, countryBias)
        for (candidate in candidates) {
            val nom = queryNominatim(candidate, limit, countryBias)
            if (nom.isNotEmpty()) return@withContext nom
        }
        // Retry without country restriction if biased search yielded nothing
        if (countryBias.isNotBlank()) {
            val globalNom = queryNominatim(clean, limit, "")
            if (globalNom.isNotEmpty()) return@withContext globalNom
        }
        // Fallback to Photon OSM geocoder
        for (candidate in candidates.take(2)) {
            val photon = queryPhoton(candidate, limit)
            if (photon.isNotEmpty()) return@withContext photon
        }
        emptyList()
    }

    private fun buildTolerantQueries(raw: String, countryBias: String): List<String> {
        val list = linkedSetOf<String>()
        val clean = raw.replace(Regex("\\s+"), " ").trim()
        list.add(clean)
        // Strip common noisy building/floor tokens that break strict OSM queries
        val stripped = clean
            .replace(Regex("""\b(edif\.?|edificio|torre|piso|ofic\.?|oficina|local|galp[oó]n|nivel|pb|mezzanina|c\.?c\.?)\b[^,]*""", RegexOption.IGNORE_CASE), "")
            .replace(Regex(",\\s*,"), ",")
            .replace(Regex("\\s+"), " ")
            .trim(',', ' ')
        if (stripped.length >= 3 && stripped != clean) list.add(stripped)
        val commaParts = clean.split(",").map { it.trim() }.filter { it.length >= 3 }
        if (commaParts.size >= 2) {
            list.add(commaParts.takeLast(2).joinToString(", "))
            list.add(commaParts.last())
        }
        if (countryBias.equals("ve", ignoreCase = true) && !clean.contains("venezuela", ignoreCase = true)) {
            list.add("$stripped, Venezuela".trim(',', ' '))
        }
        return list.filter { it.length >= 3 }.take(4)
    }

    private fun queryNominatim(query: String, limit: Int, countryBias: String): List<GeocodedPlace> = runCatching {
        val encoded = URLEncoder.encode(query, "UTF-8")
        val biasParam = if (countryBias.isNotBlank()) "&countrycodes=${URLEncoder.encode(countryBias.lowercase(), "UTF-8")}" else ""
        val url = "$NOMINATIM_BASE/search?format=json&limit=${limit.coerceIn(1, 10)}&addressdetails=1$biasParam&q=$encoded"
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", USER_AGENT)
            .header("Accept-Language", "es,en")
            .build()
        httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return@runCatching emptyList()
            val body = resp.body?.string().orEmpty()
            if (body.isBlank()) return@runCatching emptyList()
            val arr = JSONArray(body)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val lat = o.optString("lat").toDoubleOrNull() ?: continue
                    val lon = o.optString("lon").toDoubleOrNull() ?: continue
                    val name = o.optString("display_name").trim()
                    if (GeoDistanceHelper.hasValidCoords(lat, lon) && name.isNotBlank()) {
                        add(GeocodedPlace(displayName = name, latitude = lat, longitude = lon))
                    }
                }
            }
        }
    }.getOrDefault(emptyList())

    private fun queryPhoton(query: String, limit: Int): List<GeocodedPlace> = runCatching {
        val encoded = URLEncoder.encode(query, "UTF-8")
        val url = "$PHOTON_BASE?limit=${limit.coerceIn(1, 10)}&q=$encoded"
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", USER_AGENT)
            .build()
        httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return@runCatching emptyList()
            val body = resp.body?.string().orEmpty()
            if (body.isBlank()) return@runCatching emptyList()
            val features = JSONObject(body).optJSONArray("features") ?: return@runCatching emptyList()
            buildList {
                for (i in 0 until features.length()) {
                    val f = features.optJSONObject(i) ?: continue
                    val coords = f.optJSONObject("geometry")?.optJSONArray("coordinates") ?: continue
                    if (coords.length() < 2) continue
                    val lon = coords.optDouble(0, 0.0)
                    val lat = coords.optDouble(1, 0.0)
                    val props = f.optJSONObject("properties") ?: JSONObject()
                    val label = listOf(
                        props.optString("name"),
                        props.optString("street"),
                        props.optString("district"),
                        props.optString("city"),
                        props.optString("state"),
                        props.optString("country")
                    ).map { it.trim() }.filter { it.isNotBlank() }.distinct().joinToString(", ")
                    if (GeoDistanceHelper.hasValidCoords(lat, lon) && label.isNotBlank()) {
                        add(GeocodedPlace(displayName = label, latitude = lat, longitude = lon))
                    }
                }
            }
        }
    }.getOrDefault(emptyList())

    suspend fun reverseGeocode(lat: Double, lng: Double): String = withContext(Dispatchers.IO) {
        if (!GeoDistanceHelper.hasValidCoords(lat, lng)) return@withContext ""
        runCatching {
            val url = "$NOMINATIM_BASE/reverse?format=json&lat=$lat&lon=$lng&zoom=18&addressdetails=1"
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", USER_AGENT)
                .header("Accept-Language", "es,en")
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@withContext ""
                val body = resp.body?.string().orEmpty()
                if (body.isBlank()) return@withContext ""
                JSONObject(body).optString("display_name").trim()
            }
        }.getOrDefault("")
    }

    /**
     * Expands short Google Maps URLs (maps.app.goo.gl, goo.gl/maps), parses coordinates from the
     * resolved URL or HTML fallback, and finally falls back to tolerant Nominatim/Photon search
     * by place title/name when Google redirects to a consent page.
     */
    suspend fun resolveMapsLinkOrText(
        rawInput: String,
        fallbackPlaceName: String = "",
        countryBias: String = "ve"
    ): ResolvedMapsLink = withContext(Dispatchers.IO) {
        val clean = rawInput.trim()

        // 1. Direct coordinate parse (fast path, offline)
        GeoDistanceHelper.parseCoordinatesFromMapsUrl(clean)?.let { pt ->
            val rev = reverseGeocode(pt.latitude, pt.longitude)
            val cleanUrl = GeoDistanceHelper.buildGoogleMapsSearchUrl(rev.ifBlank { fallbackPlaceName }, pt.latitude, pt.longitude)
            return@withContext ResolvedMapsLink(cleanUrl, pt.latitude, pt.longitude, rev)
        }

        if (clean.startsWith("http://", ignoreCase = true) || clean.startsWith("https://", ignoreCase = true)) {
            // 2. Follow HTTP redirect hops manually (up to 8) inspecting Location headers & consent continue params
            var currentUrl = clean
            var htmlBody = ""
            runCatching {
                for (hop in 0 until 8) {
                    val req = Request.Builder()
                        .url(currentUrl)
                        .header("User-Agent", "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Mobile Safari/537.36")
                        .header("Accept-Language", "es-VE,es;q=0.9,en;q=0.8")
                        .build()
                    noRedirectClient.newCall(req).execute().use { resp ->
                        val loc = resp.header("Location")?.trim().orEmpty()
                        if (loc.isNotBlank()) {
                            val resolvedLoc = if (loc.startsWith("http")) loc else resp.request.url.resolve(loc)?.toString().orEmpty()
                            if (resolvedLoc.isNotBlank()) {
                                currentUrl = resolvedLoc
                                GeoDistanceHelper.parseCoordinatesFromMapsUrl(currentUrl)?.let { pt ->
                                    val rev = reverseGeocode(pt.latitude, pt.longitude)
                                    return@withContext ResolvedMapsLink(
                                        expandedUrl = GeoDistanceHelper.buildGoogleMapsSearchUrl(rev.ifBlank { fallbackPlaceName }, pt.latitude, pt.longitude),
                                        latitude = pt.latitude,
                                        longitude = pt.longitude,
                                        suggestedAddress = rev
                                    )
                                }
                                if (currentUrl.contains("consent.google", ignoreCase = true)) {
                                    val continueParam = Regex("""[?&]continue=([^&]+)""").find(currentUrl)?.groupValues?.getOrNull(1)
                                    if (!continueParam.isNullOrBlank()) {
                                        val decoded = runCatching { URLDecoder.decode(continueParam, "UTF-8") }.getOrDefault(continueParam)
                                        GeoDistanceHelper.parseCoordinatesFromMapsUrl(decoded)?.let { pt ->
                                            val rev = reverseGeocode(pt.latitude, pt.longitude)
                                            return@withContext ResolvedMapsLink(
                                                expandedUrl = GeoDistanceHelper.buildGoogleMapsSearchUrl(rev.ifBlank { fallbackPlaceName }, pt.latitude, pt.longitude),
                                                latitude = pt.latitude,
                                                longitude = pt.longitude,
                                                suggestedAddress = rev
                                            )
                                        }
                                        currentUrl = decoded
                                    }
                                }
                            }
                        } else {
                            htmlBody = resp.body?.string().orEmpty().take(180_000)
                            return@runCatching
                        }
                    }
                }
            }

            // 3. Parse coordinates from HTML body using multiple Google Maps patterns
            val rawTitle = (META_OG_TITLE_REGEX.find(htmlBody)?.groupValues?.getOrNull(1)
                ?: HTML_TITLE_REGEX.find(htmlBody)?.groupValues?.getOrNull(1))
                .orEmpty()
                .replace(" - Google Maps", "", ignoreCase = true)
                .replace("Google Maps", "", ignoreCase = true)
                .trim()

            for (regex in HTML_COORD_REGEXES) {
                val match = regex.find(htmlBody) ?: continue
                val lat = match.groupValues[1].toDoubleOrNull() ?: continue
                val lng = match.groupValues[2].toDoubleOrNull() ?: continue
                if (GeoDistanceHelper.hasValidCoords(lat, lng)) {
                    val rev = if (rawTitle.length >= 4) rawTitle else reverseGeocode(lat, lng)
                    return@withContext ResolvedMapsLink(
                        expandedUrl = GeoDistanceHelper.buildGoogleMapsSearchUrl(rev.ifBlank { fallbackPlaceName }, lat, lng),
                        latitude = lat,
                        longitude = lng,
                        suggestedAddress = rev
                    )
                }
            }

            // 4. Geocode extracted place name from URL (/place/... or ?q=...) or HTML title
            val placeFromUrl = Regex("""/place/([^/@?]+)""").find(currentUrl)?.groupValues?.getOrNull(1)
                ?.let { runCatching { URLDecoder.decode(it, "UTF-8").replace('+', ' ') }.getOrDefault("") }
                .orEmpty()
            val queryFromUrl = Regex("""[?&](?:q|query)=([^&]+)""").find(currentUrl)?.groupValues?.getOrNull(1)
                ?.let { runCatching { URLDecoder.decode(it, "UTF-8").replace('+', ' ') }.getOrDefault("") }
                .orEmpty()
            val queryCandidates = listOf(placeFromUrl, queryFromUrl, rawTitle, fallbackPlaceName)
                .map { it.trim() }
                .filter { it.length >= 3 }
                .distinct()
            for (q in queryCandidates) {
                val match = searchPlaces(q, limit = 1, countryBias = countryBias).firstOrNull()
                if (match != null) {
                    return@withContext ResolvedMapsLink(
                        expandedUrl = GeoDistanceHelper.buildGoogleMapsSearchUrl(match.displayName, match.latitude, match.longitude),
                        latitude = match.latitude,
                        longitude = match.longitude,
                        suggestedAddress = match.displayName
                    )
                }
            }
            return@withContext ResolvedMapsLink(currentUrl, 0.0, 0.0, rawTitle.ifBlank { placeFromUrl })
        }

        // 5. Plain text address -> tolerant Nominatim/Photon search
        val textQuery = clean.ifBlank { fallbackPlaceName }
        if (textQuery.length >= 2) {
            val match = searchPlaces(textQuery, limit = 1, countryBias = countryBias).firstOrNull()
            if (match != null) {
                return@withContext ResolvedMapsLink(
                    expandedUrl = GeoDistanceHelper.buildGoogleMapsSearchUrl(match.displayName, match.latitude, match.longitude),
                    latitude = match.latitude,
                    longitude = match.longitude,
                    suggestedAddress = match.displayName
                )
            }
        }
        ResolvedMapsLink(clean, 0.0, 0.0, "")
    }
}
