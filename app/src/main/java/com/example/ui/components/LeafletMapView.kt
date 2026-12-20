package com.example.ui.components

import android.annotation.SuppressLint
import android.os.Handler
import android.os.Looper
import android.webkit.JavascriptInterface
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import com.example.data.FriendLiveStatus
import com.example.data.LiveCoordinate
import com.example.data.LocationHistoryRecord
import com.example.data.MapMode
import org.json.JSONArray
import org.json.JSONObject

@Stable
class LeafletMapController {
    internal var webView: WebView? = null
    internal var isReady: Boolean = false

    fun zoomIn() {
        eval("if(window.mapApi) window.mapApi.zoomIn();")
    }

    fun zoomOut() {
        eval("if(window.mapApi) window.mapApi.zoomOut();")
    }

    fun centerOn(lat: Double, lng: Double, zoom: Int = 15) {
        eval("if(window.mapApi) window.mapApi.centerOn($lat, $lng, $zoom);")
    }

    fun setSearchMarker(lat: Double, lng: Double, label: String) {
        val q = JSONObject.quote(label)
        eval("if(window.mapApi) window.mapApi.setSearchMarker($lat, $lng, $q);")
    }

    fun clearSearchMarker() {
        eval("if(window.mapApi) window.mapApi.clearSearchMarker();")
    }

    fun resetBearing() {
        eval("if(window.mapApi) window.mapApi.resetView();")
    }

    fun retryTiles() {
        eval("if(window.mapApi) window.mapApi.retryLayer();")
    }

    internal fun eval(js: String) {
        val view = webView ?: return
        if (!isReady) return
        view.post {
            try {
                view.evaluateJavascript(js, null)
            } catch (_: Exception) {
                // Ignore if view is being destroyed
            }
        }
    }
}

private class MapJsBridge(
    private val mainHandler: Handler,
    private val onReady: () -> Unit,
    private val onLibraryError: () -> Unit,
    private val onLayerError: (String) -> Unit,
    private val onLayerHealthy: (String) -> Unit
) {
    @JavascriptInterface
    fun notifyReady() {
        mainHandler.post { onReady() }
    }

    @JavascriptInterface
    fun notifyLibraryError() {
        mainHandler.post { onLibraryError() }
    }

    @JavascriptInterface
    fun notifyTileError(layerKey: String) {
        mainHandler.post { onLayerError(layerKey) }
    }

    @JavascriptInterface
    fun notifyTileOk(layerKey: String) {
        mainHandler.post { onLayerHealthy(layerKey) }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun LeafletMapView(
    mapMode: MapMode,
    myLocation: LiveCoordinate?,
    friends: List<FriendLiveStatus> = emptyList(),
    historyRecords: List<LocationHistoryRecord> = emptyList(),
    controller: LeafletMapController = remember { LeafletMapController() },
    onProviderError: (MapMode?) -> Unit = {},
    onMapLoadFailed: (Boolean) -> Unit = {},
    reloadToken: Int = 0,
    modifier: Modifier = Modifier
) {
    val mainHandler = remember { Handler(Looper.getMainLooper()) }
    var readyState by remember(reloadToken) { mutableStateOf(false) }

    val bridge = remember(reloadToken) {
        MapJsBridge(
            mainHandler = mainHandler,
            onReady = {
                controller.isReady = true
                readyState = true
                onMapLoadFailed(false)
            },
            onLibraryError = {
                controller.isReady = false
                readyState = false
                onMapLoadFailed(true)
            },
            onLayerError = { layerKey ->
                onProviderError(MapMode.fromNameSafe(layerKey))
            },
            onLayerHealthy = { _ ->
                onProviderError(null)
            }
        )
    }

    val htmlContent = remember(reloadToken) { buildLeafletHtml() }

    // Push layer changes cleanly
    LaunchedEffect(readyState, mapMode) {
        if (readyState) {
            onProviderError(null)
            controller.eval("if(window.mapApi) window.mapApi.setLayer(${JSONObject.quote(mapMode.name)});")
        }
    }

    // Push user location marker
    LaunchedEffect(readyState, myLocation?.latitude, myLocation?.longitude, myLocation?.accuracyMeters) {
        if (readyState && myLocation != null) {
            controller.eval(
                "if(window.mapApi) window.mapApi.setMyLocation(${myLocation.latitude}, ${myLocation.longitude}, ${myLocation.accuracyMeters});"
            )
        }
    }

    // Push authorized friend markers
    LaunchedEffect(readyState, friends) {
        if (readyState) {
            val array = JSONArray()
            friends.forEach { status ->
                val session = status.session
                if (session != null && session.isEffectivelyActive() &&
                    session.latitude != null && session.longitude != null
                ) {
                    array.put(
                        JSONObject().apply {
                            put("id", status.friend.friendUid)
                            put("name", status.friend.friendName.take(32))
                            put("lat", session.latitude)
                            put("lng", session.longitude)
                            put("acc", if (session.shareAccuracy) (session.accuracyMeters ?: 0.0) else 0.0)
                        }
                    )
                }
            }
            controller.eval("if(window.mapApi) window.mapApi.setFriends(${JSONObject.quote(array.toString())});")
        }
    }

    // Push opt-in history records & route line
    LaunchedEffect(readyState, historyRecords) {
        if (readyState) {
            val array = JSONArray()
            historyRecords.take(50).forEach { rec ->
                array.put(
                    JSONObject().apply {
                        put("lat", rec.latitude)
                        put("lng", rec.longitude)
                        put("label", rec.placeLabel.take(40))
                    }
                )
            }
            controller.eval("if(window.mapApi) window.mapApi.setHistory(${JSONObject.quote(array.toString())});")
        }
    }

    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            WebView(ctx).apply {
                settings.apply {
                    javaScriptEnabled = true
                    domStorageEnabled = true
                    allowFileAccess = false
                    allowContentAccess = false
                    cacheMode = WebSettings.LOAD_DEFAULT
                    builtInZoomControls = false
                    displayZoomControls = false
                    useWideViewPort = true
                    loadWithOverviewMode = true
                    mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                    userAgentString = "MAP-LiveLocationTracker/1.0 (Android)"
                }
                addJavascriptInterface(bridge, "MapBridge")
                webViewClient = object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(
                        view: WebView?,
                        request: WebResourceRequest?
                    ): Boolean {
                        // Block arbitrary external navigation inside map WebView
                        return true
                    }

                    override fun onReceivedError(
                        view: WebView?,
                        request: WebResourceRequest?,
                        error: WebResourceError?
                    ) {
                        if (request?.isForMainFrame == true) {
                            onMapLoadFailed(true)
                        }
                    }
                }
                controller.webView = this
                loadDataWithBaseURL("https://map.local/", htmlContent, "text/html", "UTF-8", null)
            }
        },
        update = { view ->
            controller.webView = view
        }
    )

    DisposableEffect(Unit) {
        onDispose {
            controller.isReady = false
            controller.webView?.apply {
                removeJavascriptInterface("MapBridge")
                stopLoading()
                destroy()
            }
            controller.webView = null
        }
    }
}

private fun buildLeafletHtml(): String {
    val layersJson = JSONObject().apply {
        MapMode.entries.forEach { mode ->
            put(
                mode.name,
                JSONObject().apply {
                    put("url", mode.tileUrl)
                    put("attribution", mode.attribution)
                    put("maxZoom", mode.maxZoom)
                    put("subdomains", mode.subdomains)
                }
            )
        }
    }.toString()

    return """
<!DOCTYPE html>
<html lang="en">
<head>
  <meta charset="UTF-8" />
  <meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no" />
  <link id="leaflet-css" rel="stylesheet" href="https://unpkg.com/leaflet@1.9.4/dist/leaflet.css" crossorigin="" />
  <style>
    html, body, #map {
      margin: 0;
      padding: 0;
      width: 100%;
      height: 100%;
      background: #EEF2F7;
      font-family: sans-serif;
      overflow: hidden;
    }
    .leaflet-control-attribution {
      font-size: 9px !important;
      background: rgba(255,255,255,0.82) !important;
      color: #334155 !important;
      padding: 2px 6px !important;
      border-radius: 6px 0 0 0;
    }
    .map-user-dot {
      position: relative;
      width: 22px;
      height: 22px;
    }
    .map-user-pulse {
      position: absolute;
      inset: -10px;
      border-radius: 50%;
      background: rgba(18, 89, 207, 0.22);
      animation: mapPulse 2.2s ease-out infinite;
    }
    .map-user-core {
      position: absolute;
      inset: 3px;
      border-radius: 50%;
      background: #1259CF;
      border: 3px solid #FFFFFF;
      box-shadow: 0 2px 8px rgba(11,18,32,0.35);
    }
    @keyframes mapPulse {
      0% { transform: scale(0.5); opacity: 0.9; }
      100% { transform: scale(1.65); opacity: 0; }
    }
    .map-friend-pin {
      display: flex;
      align-items: center;
      justify-content: center;
      min-width: 34px;
      height: 34px;
      padding: 0 6px;
      border-radius: 17px;
      background: #0B1220;
      color: #FFFFFF;
      font-size: 12px;
      font-weight: 700;
      border: 2.5px solid #FFFFFF;
      box-shadow: 0 3px 10px rgba(11,18,32,0.32);
      white-space: nowrap;
    }
    .map-search-pin {
      width: 20px;
      height: 20px;
      border-radius: 50% 50% 50% 0;
      background: #DC2626;
      border: 2.5px solid #FFFFFF;
      transform: rotate(-45deg);
      box-shadow: 0 3px 8px rgba(11,18,32,0.35);
    }
    .map-history-dot {
      width: 12px;
      height: 12px;
      border-radius: 50%;
      background: #1259CF;
      border: 2px solid #FFFFFF;
      box-shadow: 0 1px 4px rgba(11,18,32,0.35);
    }
  </style>
</head>
<body>
  <div id="map"></div>
  <script>
    (function() {
      var LAYERS = $layersJson;

      function loadScript(src, onLoad, onError) {
        var s = document.createElement('script');
        s.src = src;
        s.crossOrigin = '';
        s.onload = onLoad;
        s.onerror = onError;
        document.head.appendChild(s);
      }

      function initMap() {
        if (typeof L === 'undefined') {
          if (window.MapBridge) window.MapBridge.notifyLibraryError();
          return;
        }
        var map = L.map('map', {
          center: [22.5937, 78.9629],
          zoom: 5,
          zoomControl: false,
          attributionControl: true
        });

        var currentLayer = null;
        var currentLayerKey = 'DEFAULT';
        var tileErrors = 0;
        var tileSuccess = 0;
        var userCenteredOnce = false;
        var myMarker = null;
        var myCircle = null;
        var searchMarker = null;
        var friendGroup = L.layerGroup().addTo(map);
        var historyGroup = L.layerGroup().addTo(map);

        function createPopupEl(title, subtitle) {
          var wrap = document.createElement('div');
          wrap.style.fontFamily = 'sans-serif';
          wrap.style.minWidth = '110px';
          var strong = document.createElement('strong');
          strong.textContent = title;
          strong.style.display = 'block';
          strong.style.fontSize = '13px';
          strong.style.color = '#0B1220';
          wrap.appendChild(strong);
          if (subtitle) {
            var sub = document.createElement('span');
            sub.textContent = subtitle;
            sub.style.fontSize = '11px';
            sub.style.color = '#64748B';
            wrap.appendChild(sub);
          }
          return wrap;
        }

        function setLayer(key) {
          var cfg = LAYERS[key] || LAYERS['DEFAULT'];
          currentLayerKey = LAYERS[key] ? key : 'DEFAULT';
          tileErrors = 0;
          tileSuccess = 0;
          if (currentLayer) {
            map.removeLayer(currentLayer);
            currentLayer = null;
          }
          var opts = {
            attribution: cfg.attribution,
            maxZoom: cfg.maxZoom
          };
          if (cfg.subdomains && cfg.subdomains.length > 0) {
            opts.subdomains = cfg.subdomains;
          }
          currentLayer = L.tileLayer(cfg.url, opts);
          currentLayer.on('tileload', function() {
            tileSuccess++;
            if (tileSuccess === 1 && window.MapBridge) {
              window.MapBridge.notifyTileOk(currentLayerKey);
            }
          });
          currentLayer.on('tileerror', function() {
            tileErrors++;
            if (tileErrors >= 4 && tileSuccess === 0 && window.MapBridge) {
              window.MapBridge.notifyTileError(currentLayerKey);
            }
          });
          currentLayer.addTo(map);
        }

        setLayer('DEFAULT');

        window.mapApi = {
          setLayer: setLayer,
          retryLayer: function() { setLayer(currentLayerKey); },
          zoomIn: function() { map.zoomIn(); },
          zoomOut: function() { map.zoomOut(); },
          resetView: function() {
            if (myMarker) {
              map.flyTo(myMarker.getLatLng(), Math.max(map.getZoom(), 15), { duration: 0.6 });
            }
          },
          centerOn: function(lat, lng, zoom) {
            map.flyTo([lat, lng], zoom || 15, { duration: 0.7 });
          },
          setMyLocation: function(lat, lng, acc) {
            var pos = [lat, lng];
            if (!myMarker) {
              var icon = L.divIcon({
                className: '',
                html: '<div class="map-user-dot"><div class="map-user-pulse"></div><div class="map-user-core"></div></div>',
                iconSize: [22, 22],
                iconAnchor: [11, 11]
              });
              myMarker = L.marker(pos, { icon: icon, zIndexOffset: 500 }).addTo(map);
              myMarker.bindPopup(createPopupEl('My Location', 'Accuracy ±' + Math.round(acc || 0) + ' m'));
            } else {
              myMarker.setLatLng(pos);
              myMarker.setPopupContent(createPopupEl('My Location', 'Accuracy ±' + Math.round(acc || 0) + ' m'));
            }
            if (!myCircle) {
              myCircle = L.circle(pos, {
                radius: Math.max(acc || 10, 10),
                color: '#1259CF',
                weight: 1.2,
                fillColor: '#1259CF',
                fillOpacity: 0.1
              }).addTo(map);
            } else {
              myCircle.setLatLng(pos);
              myCircle.setRadius(Math.max(acc || 10, 10));
            }
            if (!userCenteredOnce) {
              userCenteredOnce = true;
              map.setView(pos, 15, { animate: false });
            }
          },
          setFriends: function(jsonStr) {
            friendGroup.clearLayers();
            try {
              var list = JSON.parse(jsonStr);
              list.forEach(function(f) {
                var initials = (f.name || 'F').trim().split(/\s+/).map(function(p){ return p[0]; }).join('').slice(0,2).toUpperCase();
                var div = document.createElement('div');
                div.className = 'map-friend-pin';
                div.textContent = initials || 'F';
                var icon = L.divIcon({
                  className: '',
                  html: div.outerHTML,
                  iconSize: [34, 34],
                  iconAnchor: [17, 17]
                });
                var m = L.marker([f.lat, f.lng], { icon: icon, zIndexOffset: 400 });
                var sub = f.acc > 0 ? ('Live • ±' + Math.round(f.acc) + ' m') : 'Live location';
                m.bindPopup(createPopupEl(f.name || 'Friend', sub));
                friendGroup.addLayer(m);
              });
            } catch (e) {}
          },
          setHistory: function(jsonStr) {
            historyGroup.clearLayers();
            try {
              var list = JSON.parse(jsonStr);
              if (!list || list.length === 0) return;
              var latLngs = [];
              list.forEach(function(item) {
                var pt = [item.lat, item.lng];
                latLngs.push(pt);
                var icon = L.divIcon({
                  className: '',
                  html: '<div class="map-history-dot"></div>',
                  iconSize: [12, 12],
                  iconAnchor: [6, 6]
                });
                var m = L.marker(pt, { icon: icon });
                m.bindPopup(createPopupEl(item.label || 'Saved Point', item.lat.toFixed(4) + ', ' + item.lng.toFixed(4)));
                historyGroup.addLayer(m);
              });
              if (latLngs.length >= 2) {
                historyGroup.addLayer(L.polyline(latLngs, { color: '#1259CF', weight: 2.5, dashArray: '6,6', opacity: 0.75 }));
              }
              var bounds = L.latLngBounds(latLngs);
              if (bounds.isValid()) {
                map.fitBounds(bounds, { padding: [36, 36], maxZoom: 15 });
              }
            } catch (e) {}
          },
          setSearchMarker: function(lat, lng, label) {
            if (searchMarker) map.removeLayer(searchMarker);
            var icon = L.divIcon({
              className: '',
              html: '<div class="map-search-pin"></div>',
              iconSize: [20, 20],
              iconAnchor: [10, 20]
            });
            searchMarker = L.marker([lat, lng], { icon: icon, zIndexOffset: 600 }).addTo(map);
            searchMarker.bindPopup(createPopupEl(label || 'Place', lat.toFixed(4) + ', ' + lng.toFixed(4))).openPopup();
            map.flyTo([lat, lng], 15, { duration: 0.7 });
          },
          clearSearchMarker: function() {
            if (searchMarker) {
              map.removeLayer(searchMarker);
              searchMarker = null;
            }
          }
        };

        if (window.MapBridge) window.MapBridge.notifyReady();
      }

      loadScript('https://unpkg.com/leaflet@1.9.4/dist/leaflet.js', initMap, function() {
        var css = document.getElementById('leaflet-css');
        if (css) css.href = 'https://cdn.jsdelivr.net/npm/leaflet@1.9.4/dist/leaflet.css';
        loadScript('https://cdn.jsdelivr.net/npm/leaflet@1.9.4/dist/leaflet.js', initMap, function() {
          if (window.MapBridge) window.MapBridge.notifyLibraryError();
        });
      });
    })();
  </script>
</body>
</html>
    """.trimIndent()
}
