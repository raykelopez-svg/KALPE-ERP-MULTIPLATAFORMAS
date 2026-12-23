package com.kalpe.app.ui.components

import com.kalpe.app.ui.theme.kalpeColors
import android.annotation.SuppressLint
import android.os.Build
import android.view.MotionEvent
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.kalpe.app.data.util.GeoDistanceHelper
import com.kalpe.app.data.util.GeoGeocoderService
import com.kalpe.app.data.util.GeocodedPlace
import com.kalpe.app.ui.theme.AmberContainer
import com.kalpe.app.ui.theme.AmberTertiary
import com.kalpe.app.ui.theme.CyanContainer
import com.kalpe.app.ui.theme.CyanSecondary
import com.kalpe.app.ui.theme.EmeraldContainer
import com.kalpe.app.ui.theme.EmeraldSuccess
import com.kalpe.app.ui.theme.NavyContainer
import com.kalpe.app.ui.theme.NavyPrimary
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

data class MapRoutePin(
    val label: String,
    val latitude: Double,
    val longitude: Double,
    val role: String = "STOP", // ORIGIN | ACTIVE | STOP | DONE | SKIPPED
    val orderNumber: Int = 0
)

private const val DEFAULT_CARACAS_LAT = 10.4806
private const val DEFAULT_CARACAS_LNG = -66.9036
private const val MAP_BASE_URL = "https://kalpe.app/"
private const val MAP_USER_AGENT = "KalpeERP/1.0 (Android WebView; https://kalpe.app)"

@SuppressLint("SetJavaScriptEnabled", "ClickableViewAccessibility")
private fun WebView.configureForMap() {
    layoutParams = ViewGroup.LayoutParams(
        ViewGroup.LayoutParams.MATCH_PARENT,
        ViewGroup.LayoutParams.MATCH_PARENT
    )
    setBackgroundColor(android.graphics.Color.parseColor("#E8EEF5"))
    settings.apply {
        javaScriptEnabled = true
        domStorageEnabled = true
        databaseEnabled = true
        loadWithOverviewMode = true
        useWideViewPort = true
        allowContentAccess = true
        cacheMode = WebSettings.LOAD_DEFAULT
        mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
        userAgentString = MAP_USER_AGENT
        setSupportZoom(true)
        builtInZoomControls = false
        displayZoomControls = false
    }
    // Prevent parent Compose verticalScroll / LazyColumn from stealing map pan/zoom gestures
    setOnTouchListener { v, event ->
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> v.parent?.requestDisallowInterceptTouchEvent(true)
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> v.parent?.requestDisallowInterceptTouchEvent(false)
        }
        false
    }
}

private fun WebView.disposeSafely() {
    runCatching {
        stopLoading()
        webChromeClient = WebChromeClient()
        webViewClient = WebViewClient()
        onPause()
        loadUrl("about:blank")
        clearHistory()
        removeAllViews()
        (parent as? ViewGroup)?.removeView(this)
        destroy()
    }
}

private fun leafletLoaderSnippet(initBody: String): String = """
<script>
  function notifyReady() {
    if (window.KalpeMapBridge && window.KalpeMapBridge.onMapReady) {
      window.KalpeMapBridge.onMapReady();
    }
  }
  function notifyError(msg) {
    if (window.KalpeMapBridge && window.KalpeMapBridge.onMapError) {
      window.KalpeMapBridge.onMapError(String(msg || 'Error de red cargando el mapa'));
    }
  }
  function addTilesWithFallback(map) {
    var sources = [
      {
        url: 'https://tile.openstreetmap.org/{z}/{x}/{y}.png',
        opts: { maxZoom: 19, attribution: '&copy; OpenStreetMap' }
      },
      {
        url: 'https://server.arcgisonline.com/ArcGIS/rest/services/World_Street_Map/MapServer/tile/{z}/{y}/{x}',
        opts: { maxZoom: 19, attribution: '&copy; Esri / OpenStreetMap' }
      },
      {
        url: 'https://a.tile.openstreetmap.fr/hot/{z}/{x}/{y}.png',
        opts: { maxZoom: 19, attribution: '&copy; OpenStreetMap HOT' }
      }
    ];
    var idx = 0;
    var activeLayer = null;
    var errorCount = 0;
    var loadedAny = false;
    function mountLayer(i) {
      if (i >= sources.length) {
        notifyReady();
        return;
      }
      idx = i;
      errorCount = 0;
      loadedAny = false;
      if (activeLayer) { map.removeLayer(activeLayer); }
      var layer = L.tileLayer(sources[i].url, sources[i].opts);
      layer.on('tileload', function() { loadedAny = true; notifyReady(); });
      layer.on('load', function() { notifyReady(); });
      layer.on('tileerror', function() {
        errorCount += 1;
        if (!loadedAny && errorCount >= 2) {
          mountLayer(i + 1);
        }
      });
      activeLayer = layer;
      layer.addTo(map);
      setTimeout(function() {
        if (!loadedAny && idx === i && i + 1 < sources.length) {
          mountLayer(i + 1);
        }
      }, 4500);
    }
    mountLayer(0);
    setTimeout(function() { map.invalidateSize(true); notifyReady(); }, 900);
  }
  function loadScript(urls, idx, onOk, onFail) {
    if (idx >= urls.length) { onFail(); return; }
    var s = document.createElement('script');
    s.src = urls[idx];
    s.onload = onOk;
    s.onerror = function() { loadScript(urls, idx + 1, onOk, onFail); };
    document.head.appendChild(s);
  }
  function startMap() {
    if (typeof L === 'undefined') {
      notifyError('No se pudo cargar la librería de mapas. Verifica tu conexión a internet.');
      return;
    }
    try {
      $initBody
    } catch (err) {
      notifyError(err && err.message ? err.message : 'Error iniciando mapa');
    }
  }
  loadScript([
    'https://cdn.jsdelivr.net/npm/leaflet@1.9.4/dist/leaflet.js',
    'https://unpkg.com/leaflet@1.9.4/dist/leaflet.js',
    'https://cdnjs.cloudflare.com/ajax/libs/leaflet/1.9.4/leaflet.js'
  ], 0, startMap, function() {
    notifyError('Sin acceso a tiles/CDN de mapas. Puedes fijar coordenadas manualmente o reintentar.');
  });
</script>
""".trimIndent()

private fun buildLeafletPickerHtml(initialLat: Double, initialLng: Double): String = """
<!DOCTYPE html>
<html>
<head>
<meta charset="utf-8"/>
<meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no"/>
<link rel="stylesheet" href="https://cdn.jsdelivr.net/npm/leaflet@1.9.4/dist/leaflet.css" onerror="this.onerror=null;this.href='https://unpkg.com/leaflet@1.9.4/dist/leaflet.css';"/>
<style>
  html, body, #map { height: 100%; width: 100%; margin: 0; padding: 0; background: #e8eef5; overflow: hidden; }
  .leaflet-control-attribution { font-size: 8px !important; }
</style>
</head>
<body>
<div id="map"></div>
${leafletLoaderSnippet("""
  var map = L.map('map', { zoomControl: true }).setView([$initialLat, $initialLng], 14);
  addTilesWithFallback(map);
  var marker = L.marker([$initialLat, $initialLng], { draggable: true }).addTo(map);
  function notifyPin(lat, lng) {
    if (window.KalpeMapBridge && window.KalpeMapBridge.onPinMoved) {
      window.KalpeMapBridge.onPinMoved(lat, lng);
    }
  }
  map.on('click', function(e) {
    marker.setLatLng(e.latlng);
    notifyPin(e.latlng.lat, e.latlng.lng);
  });
  marker.on('dragend', function() {
    var pos = marker.getLatLng();
    notifyPin(pos.lat, pos.lng);
  });
  window.movePinTo = function(lat, lng, zoom) {
    marker.setLatLng([lat, lng]);
    map.setView([lat, lng], zoom || 16);
    setTimeout(function() { map.invalidateSize(true); }, 150);
  };
""")}
</body>
</html>
""".trimIndent()

private fun buildLeafletRouteHtml(pinsJson: String): String = """
<!DOCTYPE html>
<html>
<head>
<meta charset="utf-8"/>
<meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no"/>
<link rel="stylesheet" href="https://cdn.jsdelivr.net/npm/leaflet@1.9.4/dist/leaflet.css" onerror="this.onerror=null;this.href='https://unpkg.com/leaflet@1.9.4/dist/leaflet.css';"/>
<style>
  html, body, #map { height: 100%; width: 100%; margin: 0; padding: 0; background: #e8eef5; overflow: hidden; }
  .leaflet-control-attribution { font-size: 8px !important; }
  .pin-badge {
    display: flex; align-items: center; justify-content: center;
    width: 26px; height: 26px; border-radius: 999px;
    color: #fff; font-weight: bold; font-size: 11px;
    border: 2px solid #fff; box-shadow: 0 2px 6px rgba(0,0,0,0.3);
    font-family: sans-serif;
  }
</style>
</head>
<body>
<div id="map"></div>
${leafletLoaderSnippet("""
  var map = L.map('map', { zoomControl: true }).setView([$DEFAULT_CARACAS_LAT, $DEFAULT_CARACAS_LNG], 12);
  addTilesWithFallback(map);
  var layerGroup = L.layerGroup().addTo(map);
  window.renderRoutePins = function(pins) {
    layerGroup.clearLayers();
    if (!pins || pins.length === 0) {
      map.setView([$DEFAULT_CARACAS_LAT, $DEFAULT_CARACAS_LNG], 12);
      return;
    }
    var latLngs = [];
    pins.forEach(function(p) {
      if (Math.abs(p.lat) < 0.0001 && Math.abs(p.lng) < 0.0001) return;
      var bg = '#0A2540';
      var txt = p.order > 0 ? String(p.order) : 'S';
      if (p.role === 'ORIGIN') { bg = '#1E3A5F'; txt = 'S'; }
      else if (p.role === 'DRIVER_GPS') { bg = '#0F766E'; txt = 'G'; }
      else if (p.role === 'ACTIVE') { bg = '#2563EB'; }
      else if (p.role === 'DONE') { bg = '#059669'; }
      else if (p.role === 'SKIPPED') { bg = '#B91C1C'; }
      else { bg = '#B45309'; }
      var icon = L.divIcon({
        className: '',
        html: '<div class="pin-badge" style="background:' + bg + ';">' + txt + '</div>',
        iconSize: [26, 26],
        iconAnchor: [13, 13]
      });
      L.marker([p.lat, p.lng], { icon: icon }).bindPopup(p.label || '').addTo(layerGroup);
      if (p.role !== 'SKIPPED') {
        latLngs.push([p.lat, p.lng]);
      }
    });
    if (latLngs.length >= 2) {
      var fallbackLine = L.polyline(latLngs, { color: '#3B5978', weight: 3, opacity: 0.65, dashArray: '7, 6' }).addTo(layerGroup);
      map.fitBounds(L.latLngBounds(latLngs).pad(0.24));
      try {
        var coordsParam = latLngs.map(function(pt) { return pt[1] + ',' + pt[0]; }).join(';');
        var osrmUrl = 'https://router.project-osrm.org/route/v1/driving/' + coordsParam + '?overview=full&geometries=geojson';
        fetch(osrmUrl)
          .then(function(r) { return r.ok ? r.json() : null; })
          .then(function(data) {
            if (data && data.routes && data.routes[0] && data.routes[0].geometry && data.routes[0].geometry.coordinates) {
              var roadPts = data.routes[0].geometry.coordinates.map(function(c) { return [c[1], c[0]]; });
              if (roadPts.length >= 2) {
                layerGroup.removeLayer(fallbackLine);
                var roadLine = L.polyline(roadPts, { color: '#1E3A5F', weight: 4.5, opacity: 0.92 }).addTo(layerGroup);
                map.fitBounds(roadLine.getBounds().pad(0.22));
              }
            }
          })
          .catch(function() {});
      } catch (e) {}
    } else if (latLngs.length === 1) {
      map.setView(latLngs[0], 15);
    }
    setTimeout(function() { map.invalidateSize(true); }, 150);
  };
  window.renderRoutePins($pinsJson);
""")}
</body>
</html>
""".trimIndent()

/**
 * Embedded interactive OpenStreetMap + Carto + Leaflet route preview for TransportTrips.
 * Guarantees explicit bounded height, loading indicator, and retry fallback (never blank white).
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun InteractiveRouteWebMap(
    pins: List<MapRoutePin>,
    modifier: Modifier = Modifier,
    height: Dp = 240.dp
) {
    val scope = rememberCoroutineScope()
    val validPins = remember(pins) {
        pins.filter { GeoDistanceHelper.hasValidCoords(it.latitude, it.longitude) }
    }
    val pinsJson = remember(validPins) {
        JSONArray().apply {
            validPins.forEach { p ->
                put(
                    JSONObject().apply {
                        put("label", p.label)
                        put("lat", p.latitude)
                        put("lng", p.longitude)
                        put("role", p.role)
                        put("order", p.orderNumber)
                    }
                )
            }
        }.toString()
    }
    var reloadNonce by remember { mutableIntStateOf(0) }
    var isLoading by remember { mutableStateOf(true) }
    var errorText by remember { mutableStateOf<String?>(null) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    val htmlToLoad = remember(reloadNonce) { buildLeafletRouteHtml(pinsJson) }

    LaunchedEffect(pinsJson, webViewRef, isLoading) {
        if (!isLoading) {
            webViewRef?.evaluateJavascript("window.renderRoutePins && window.renderRoutePins($pinsJson);", null)
        }
    }

    LaunchedEffect(reloadNonce) {
        isLoading = true
        errorText = null
    }

    DisposableEffect(reloadNonce) {
        onDispose {
            webViewRef?.disposeSafely()
            webViewRef = null
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height.coerceAtLeast(200.dp))
            .clip(RoundedCornerShape(14.dp))
            .background(Color(0xFFE8EEF5))
    ) {
        key(reloadNonce) {
            AndroidView(
                factory = { ctx ->
                    WebView(ctx).apply {
                        configureForMap()
                        webChromeClient = WebChromeClient()
                        webViewClient = object : WebViewClient() {
                            override fun onPageFinished(view: WebView?, url: String?) {
                                super.onPageFinished(view, url)
                                view?.evaluateJavascript("window.renderRoutePins && window.renderRoutePins($pinsJson);", null)
                            }

                            override fun onReceivedError(
                                view: WebView?,
                                request: WebResourceRequest?,
                                error: WebResourceError?
                            ) {
                                super.onReceivedError(view, request, error)
                                if (request?.isForMainFrame == true) {
                                    scope.launch {
                                        isLoading = false
                                        errorText = "No se pudo cargar el mapa (${error?.description ?: "sin conexión"})."
                                    }
                                }
                            }

                            override fun onRenderProcessGone(
                                view: WebView?,
                                detail: RenderProcessGoneDetail?
                            ): Boolean {
                                val didCrash = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                    detail?.didCrash() == true
                                } else {
                                    true
                                }
                                view?.let { crashedView ->
                                    if (webViewRef === crashedView) {
                                        webViewRef = null
                                    }
                                    crashedView.disposeSafely()
                                }
                                scope.launch {
                                    isLoading = false
                                    errorText = if (didCrash) {
                                        "El visor del mapa se detuvo temporalmente. Toca Reintentar mapa."
                                    } else {
                                        "El sistema liberó memoria del mapa. Toca Reintentar mapa."
                                    }
                                }
                                return true
                            }
                        }
                        addJavascriptInterface(
                            object {
                                @JavascriptInterface
                                fun onMapReady() {
                                    scope.launch {
                                        isLoading = false
                                        errorText = null
                                    }
                                }

                                @JavascriptInterface
                                fun onMapError(msg: String) {
                                    scope.launch {
                                        isLoading = false
                                        errorText = msg.ifBlank { "Error de red cargando el mapa." }
                                    }
                                }
                            },
                            "KalpeMapBridge"
                        )
                        loadDataWithBaseURL(MAP_BASE_URL, htmlToLoad, "text/html", "UTF-8", null)
                        webViewRef = this
                    }
                },
                modifier = Modifier.fillMaxSize()
            )
        }

        if (isLoading && errorText == null) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                modifier = Modifier.align(Alignment.Center)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    Text("Cargando mapa interactivo...", style = MaterialTheme.typography.labelMedium)
                }
            }
        }

        if (errorText != null) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                border = BorderStroke(1.dp, AmberTertiary.copy(alpha = 0.5f)),
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(14.dp)
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = errorText!!,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    FilledTonalButton(
                        onClick = { reloadNonce++ },
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Reintentar mapa")
                    }
                }
            }
        } else if (validPins.isEmpty() && !isLoading) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(10.dp)
            ) {
                Text(
                    text = "Fija coordenadas con el selector o enlace Google Maps para trazar la ruta.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                )
            }
        }
    }
}

/**
 * Full interactive OpenStreetMap/Carto pin picker with:
 * - Short/full Google Maps link resolver (OkHttp + HTML fallback)
 * - Tolerant Nominatim/Photon address search with editable regional bias (Venezuela / Global)
 * - Explicit 360.dp WebView height, loading indicator, retry button, and manual pin placement
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun InteractiveLocationPickerDialog(
    title: String = "Selector Interactivo de Ubicación",
    initialName: String = "",
    initialAddress: String = "",
    initialMapsUrl: String = "",
    initialLat: Double = 0.0,
    initialLng: Double = 0.0,
    onDismiss: () -> Unit,
    onConfirm: (latitude: Double, longitude: Double, cleanMapsUrl: String, suggestedAddress: String) -> Unit
) {
    val scope = rememberCoroutineScope()
    val hasInitial = GeoDistanceHelper.hasValidCoords(initialLat, initialLng)
    var selectedLat by remember { mutableDoubleStateOf(if (hasInitial) initialLat else DEFAULT_CARACAS_LAT) }
    var selectedLng by remember { mutableDoubleStateOf(if (hasInitial) initialLng else DEFAULT_CARACAS_LNG) }
    var hasUserPin by remember { mutableStateOf(hasInitial) }

    var searchQuery by remember { mutableStateOf(initialAddress.ifBlank { initialName }) }
    var countryBias by remember { mutableStateOf("ve") }
    var linkInput by remember { mutableStateOf(initialMapsUrl) }
    var resolvedAddress by remember { mutableStateOf(initialAddress) }
    var searchResults by remember { mutableStateOf<List<GeocodedPlace>>(emptyList()) }
    var isSearching by remember { mutableStateOf(false) }
    var isResolvingLink by remember { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf("") }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var mapReloadNonce by remember { mutableIntStateOf(0) }
    var mapLoading by remember { mutableStateOf(true) }
    var mapError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(searchQuery, countryBias) {
        val q = searchQuery.trim()
        if (q.length < 4 || q == initialAddress.trim() || q == resolvedAddress.trim()) return@LaunchedEffect
        delay(850L)
        isSearching = true
        val res = GeoGeocoderService.searchPlaces(q, limit = 6, countryBias = countryBias)
        searchResults = res
        isSearching = false
    }

    LaunchedEffect(Unit) {
        if (!hasInitial && initialMapsUrl.isNotBlank()) {
            isResolvingLink = true
            val res = GeoGeocoderService.resolveMapsLinkOrText(initialMapsUrl, initialName, countryBias)
            if (res.hasValidCoords()) {
                selectedLat = res.latitude
                selectedLng = res.longitude
                hasUserPin = true
                if (resolvedAddress.isBlank() && res.suggestedAddress.isNotBlank()) {
                    resolvedAddress = res.suggestedAddress
                }
                webViewRef?.evaluateJavascript("window.movePinTo && window.movePinTo(${res.latitude}, ${res.longitude}, 16);", null)
                statusMessage = "Coordenadas extraídas del enlace Google Maps."
            }
            isResolvingLink = false
        }
    }

    val htmlToLoad = remember(mapReloadNonce) { buildLeafletPickerHtml(selectedLat, selectedLng) }

    LaunchedEffect(mapReloadNonce) {
        mapLoading = true
        mapError = null
    }

    DisposableEffect(mapReloadNonce) {
        onDispose {
            webViewRef?.disposeSafely()
            webViewRef = null
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .systemBarsPadding()
                .imePadding()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            contentAlignment = Alignment.Center
        ) {
            val maxDialogHeight = (maxHeight - 4.dp).coerceAtLeast(360.dp)
            val mapHeight = (maxDialogHeight * 0.34f).coerceIn(190.dp, 260.dp)
            Surface(
                shape = MaterialTheme.shapes.extraLarge,
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 3.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 600.dp)
                    .heightIn(max = maxDialogHeight)
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Rounded.Map, contentDescription = null, tint = kalpeColors.navy)
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = title,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Rounded.Close, contentDescription = "Cerrar selector de mapa")
                        }
                    }
                    HorizontalDivider()
                    Column(
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {

                // Short/Full Google Maps link expander
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = linkInput,
                        onValueChange = { linkInput = it },
                        label = { Text("Enlace Google Maps o lat,lng") },
                        placeholder = { Text("https://maps.app.goo.gl/...") },
                        leadingIcon = { Icon(Icons.Rounded.Link, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("map_picker_link_input")
                    )
                    FilledTonalButton(
                        onClick = {
                            scope.launch {
                                isResolvingLink = true
                                statusMessage = "Resolviendo enlace o dirección..."
                                val res = GeoGeocoderService.resolveMapsLinkOrText(linkInput, initialName, countryBias)
                                if (res.hasValidCoords()) {
                                    selectedLat = res.latitude
                                    selectedLng = res.longitude
                                    hasUserPin = true
                                    if (res.suggestedAddress.isNotBlank()) {
                                        resolvedAddress = res.suggestedAddress
                                    }
                                    webViewRef?.evaluateJavascript("window.movePinTo && window.movePinTo(${res.latitude}, ${res.longitude}, 16);", null)
                                    statusMessage = "Pin fijado desde enlace verificable."
                                } else {
                                    statusMessage = "No se pudo extraer coordenada exacta; toca el mapa para fijar el pin manualmente."
                                }
                                isResolvingLink = false
                            }
                        },
                        enabled = !isResolvingLink && linkInput.isNotBlank(),
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        if (isResolvingLink) CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        else Text("Resolver")
                    }
                }

                // Tolerant Address search box + editable regional bias
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        label = { Text("Buscar dirección o referencia") },
                        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("map_picker_search_input")
                    )
                    FilledTonalButton(
                        onClick = {
                            scope.launch {
                                isSearching = true
                                val found = GeoGeocoderService.searchPlaces(searchQuery, limit = 6, countryBias = countryBias)
                                searchResults = found
                                statusMessage = if (found.isEmpty()) {
                                    "Sin coincidencias exactas para \"$searchQuery\". Prueba cambiar a Global o toca el mapa para fijar el pin."
                                } else {
                                    "${found.size} sugerencia(s) encontradas."
                                }
                                isSearching = false
                            }
                        },
                        enabled = !isSearching && searchQuery.trim().length >= 2,
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        if (isSearching) CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        else Text("Buscar")
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.Public, contentDescription = null, tint = kalpeColors.slate, modifier = Modifier.size(16.dp))
                    Text("Sesgo búsqueda:", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    FilterChip(
                        selected = countryBias == "ve",
                        onClick = { countryBias = "ve" },
                        label = { Text("Venezuela", style = MaterialTheme.typography.labelSmall) }
                    )
                    FilterChip(
                        selected = countryBias.isEmpty(),
                        onClick = { countryBias = "" },
                        label = { Text("Global", style = MaterialTheme.typography.labelSmall) }
                    )
                }

                if (searchResults.isNotEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 150.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        searchResults.forEach { place ->
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        selectedLat = place.latitude
                                        selectedLng = place.longitude
                                        resolvedAddress = place.displayName
                                        hasUserPin = true
                                        searchResults = emptyList()
                                        statusMessage = "Ubicación fijada en el mapa."
                                        webViewRef?.evaluateJavascript(
                                            "window.movePinTo && window.movePinTo(${place.latitude}, ${place.longitude}, 16);",
                                            null
                                        )
                                    }
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(Icons.Rounded.LocationOn, contentDescription = null, tint = kalpeColors.slate, modifier = Modifier.size(18.dp))
                                    Text(
                                        text = place.displayName,
                                        style = MaterialTheme.typography.bodySmall,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }

                // Adaptive Interactive Leaflet/OSM WebView Map
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(mapHeight)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0xFFE8EEF5))
                ) {
                    key(mapReloadNonce) {
                        AndroidView(
                            factory = { ctx ->
                                WebView(ctx).apply {
                                    configureForMap()
                                    webChromeClient = WebChromeClient()
                                    webViewClient = object : WebViewClient() {
                                        override fun onReceivedError(
                                            view: WebView?,
                                            request: WebResourceRequest?,
                                            error: WebResourceError?
                                        ) {
                                            super.onReceivedError(view, request, error)
                                            if (request?.isForMainFrame == true) {
                                                scope.launch {
                                                    mapLoading = false
                                                    mapError = "Sin conexión al mapa (${error?.description ?: "error de red"})."
                                                }
                                            }
                                        }

                                        override fun onRenderProcessGone(
                                            view: WebView?,
                                            detail: RenderProcessGoneDetail?
                                        ): Boolean {
                                            val didCrash = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                                detail?.didCrash() == true
                                            } else {
                                                true
                                            }
                                            view?.let { crashedView ->
                                                if (webViewRef === crashedView) {
                                                    webViewRef = null
                                                }
                                                crashedView.disposeSafely()
                                            }
                                            scope.launch {
                                                mapLoading = false
                                                mapError = if (didCrash) {
                                                    "El visor del mapa se detuvo temporalmente. Toca Reintentar mapa."
                                                } else {
                                                    "El sistema liberó memoria del mapa. Toca Reintentar mapa."
                                                }
                                            }
                                            return true
                                        }
                                    }
                                    addJavascriptInterface(
                                        object {
                                            @JavascriptInterface
                                            fun onMapReady() {
                                                scope.launch {
                                                    mapLoading = false
                                                    mapError = null
                                                }
                                            }

                                            @JavascriptInterface
                                            fun onMapError(msg: String) {
                                                scope.launch {
                                                    mapLoading = false
                                                    mapError = msg.ifBlank { "No se pudieron cargar los tiles del mapa." }
                                                }
                                            }

                                            @JavascriptInterface
                                            fun onPinMoved(lat: Double, lng: Double) {
                                                scope.launch {
                                                    selectedLat = lat
                                                    selectedLng = lng
                                                    hasUserPin = true
                                                    statusMessage = "Pin actualizado. Obteniendo dirección..."
                                                    val addr = GeoGeocoderService.reverseGeocode(lat, lng)
                                                    if (addr.isNotBlank()) {
                                                        resolvedAddress = addr
                                                        statusMessage = "Dirección sugerida lista."
                                                    } else {
                                                        statusMessage = "Coordenadas fijadas manualmente."
                                                    }
                                                }
                                            }
                                        },
                                        "KalpeMapBridge"
                                    )
                                    loadDataWithBaseURL(MAP_BASE_URL, htmlToLoad, "text/html", "UTF-8", null)
                                    webViewRef = this
                                }
                            },
                            modifier = Modifier.fillMaxSize()
                        )
                    }

                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = kalpeColors.navy.copy(alpha = 0.9f),
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(10.dp)
                    ) {
                        Text(
                            text = "Toca el mapa o arrastra el pin",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }

                    if (mapLoading && mapError == null) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
                            modifier = Modifier.align(Alignment.Center)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                                Text("Cargando mapa...", style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }

                    if (mapError != null) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                            border = BorderStroke(1.dp, AmberTertiary.copy(alpha = 0.5f)),
                            modifier = Modifier
                                .align(Alignment.Center)
                                .padding(14.dp)
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(mapError!!, style = MaterialTheme.typography.labelSmall)
                                FilledTonalButton(
                                    onClick = { mapReloadNonce++ },
                                    modifier = Modifier.heightIn(min = 48.dp)
                                ) {
                                    Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Reintentar mapa")
                                }
                            }
                        }
                    }
                }

                // Selected coordinate summary box
                ErpMetadataBox(
                    containerColor = if (hasUserPin) EmeraldContainer.copy(alpha = 0.55f) else CyanContainer.copy(alpha = 0.45f),
                    borderColor = if (hasUserPin) EmeraldSuccess.copy(alpha = 0.4f) else CyanSecondary.copy(alpha = 0.35f)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(
                                Icons.Rounded.MyLocation,
                                contentDescription = null,
                                tint = if (hasUserPin) kalpeColors.success else kalpeColors.slate,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = String.format(Locale.US, "%.6f, %.6f", selectedLat, selectedLng),
                                style = MaterialTheme.typography.labelMedium,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                                color = kalpeColors.navy
                            )
                        }
                        if (hasUserPin) {
                            ErpStatusPill("Pin verificado", EmeraldContainer, EmeraldSuccess)
                        }
                    }
                    if (resolvedAddress.isNotBlank()) {
                        Text(
                            text = resolvedAddress,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (statusMessage.isNotBlank()) {
                        Text(
                            text = statusMessage,
                            style = MaterialTheme.typography.labelSmall,
                            color = kalpeColors.slate
                        )
                    }
                }

                    }
                    HorizontalDivider()
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = onDismiss,
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                        ) {
                            Text("Cancelar")
                        }
                        Button(
                            onClick = {
                                val cleanUrl = GeoDistanceHelper.buildGoogleMapsSearchUrl(
                                    address = resolvedAddress.ifBlank { initialName },
                                    lat = selectedLat,
                                    lng = selectedLng
                                )
                                onConfirm(selectedLat, selectedLng, cleanUrl, resolvedAddress)
                            },
                            modifier = Modifier
                                .weight(1.3f)
                                .heightIn(min = 48.dp)
                                .testTag("map_picker_confirm_button")
                        ) {
                            Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Usar Ubicación")
                        }
                    }
                }
            }
        }
    }
}

/**
 * Elevated location selector card reusable across Suppliers, Clients, Companies, Transport, and Special Services.
 */
@Composable
fun ErpLocationSelectorCard(
    address: String,
    mapsUrl: String,
    latitude: Double,
    longitude: Double,
    entityName: String,
    onUpdateLocation: (newAddress: String?, newMapsUrl: String, newLat: Double, newLng: Double) -> Unit,
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()
    var showPicker by remember { mutableStateOf(false) }
    var isResolving by remember { mutableStateOf(false) }
    var resolveHint by remember { mutableStateOf("") }
    val hasCoords = GeoDistanceHelper.hasValidCoords(latitude, longitude)

    ErpMetadataBox(
        containerColor = if (hasCoords) EmeraldContainer.copy(alpha = 0.35f) else NavyContainer.copy(alpha = 0.28f),
        borderColor = if (hasCoords) EmeraldSuccess.copy(alpha = 0.35f) else NavyPrimary.copy(alpha = 0.25f),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Ubicación GPS y Mapa",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = kalpeColors.navy
            )
            ErpStatusPill(
                label = if (hasCoords) "Pin Exacto" else "Sin Coordenadas",
                containerColor = if (hasCoords) kalpeColors.successContainer else kalpeColors.slateContainer,
                contentColor = if (hasCoords) kalpeColors.success else kalpeColors.slate
            )
        }
        if (hasCoords) {
            Text(
                text = String.format(Locale.US, "Coords: %.5f, %.5f", latitude, longitude),
                style = MaterialTheme.typography.labelSmall,
                fontFamily = FontFamily.Monospace,
                color = kalpeColors.success
            )
        }
        OutlinedTextField(
            value = mapsUrl,
            onValueChange = { url ->
                val parsed = GeoDistanceHelper.parseCoordinatesFromMapsUrl(url)
                if (parsed != null) {
                    resolveHint = "Coordenadas detectadas automáticamente."
                    onUpdateLocation(null, url, parsed.latitude, parsed.longitude)
                } else {
                    onUpdateLocation(null, url, latitude, longitude)
                }
            },
            label = { Text("Enlace Google Maps (corto o largo) o dirección") },
            placeholder = { Text("https://maps.app.goo.gl/... o 10.48,-66.90") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilledTonalButton(
                onClick = { showPicker = true },
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("open_interactive_map_picker_button")
            ) {
                Icon(Icons.Rounded.Map, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Fijar en Mapa", maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (mapsUrl.isNotBlank() || address.isNotBlank()) {
                OutlinedButton(
                    onClick = {
                        scope.launch {
                            isResolving = true
                            resolveHint = "Resolviendo ubicación..."
                            val res = GeoGeocoderService.resolveMapsLinkOrText(
                                rawInput = mapsUrl.ifBlank { address },
                                fallbackPlaceName = entityName
                            )
                            if (res.hasValidCoords()) {
                                resolveHint = "Coordenadas verificadas (${String.format(Locale.US, "%.4f, %.4f", res.latitude, res.longitude)})."
                                onUpdateLocation(
                                    res.suggestedAddress.takeIf { it.isNotBlank() && address.isBlank() },
                                    res.expandedUrl,
                                    res.latitude,
                                    res.longitude
                                )
                            } else {
                                resolveHint = "No se encontró automático. Usa 'Fijar en Mapa' para marcar el pin."
                            }
                            isResolving = false
                        }
                    },
                    enabled = !isResolving,
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    if (isResolving) CircularProgressIndicator(modifier = Modifier.size(15.dp), strokeWidth = 2.dp)
                    else Text("Verificar")
                }
            }
        }
        if (resolveHint.isNotBlank()) {
            Text(
                text = resolveHint,
                style = MaterialTheme.typography.labelSmall,
                color = if (resolveHint.contains("verificadas") || resolveHint.contains("detectadas")) EmeraldSuccess else AmberTertiary
            )
        }
    }

    if (showPicker) {
        InteractiveLocationPickerDialog(
            title = if (entityName.isNotBlank()) "Mapa: $entityName" else "Seleccionar Ubicación en Mapa",
            initialName = entityName,
            initialAddress = address,
            initialMapsUrl = mapsUrl,
            initialLat = latitude,
            initialLng = longitude,
            onDismiss = { showPicker = false },
            onConfirm = { lat, lng, cleanUrl, suggestedAddr ->
                onUpdateLocation(
                    suggestedAddr.takeIf { it.isNotBlank() },
                    cleanUrl,
                    lat,
                    lng
                )
                resolveHint = "Pin exacto confirmado."
                showPicker = false
            }
        )
    }
}
