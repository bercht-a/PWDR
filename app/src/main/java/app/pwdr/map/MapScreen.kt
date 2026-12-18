package app.pwdr.map

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import app.pwdr.R
import app.pwdr.ui.ResortScreen
import androidx.compose.foundation.clickable
import app.pwdr.social.AuthState
import app.pwdr.social.FriendsOnMap
import app.pwdr.social.Social
import app.pwdr.ui.AvatarImage
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.produceState
import kotlinx.coroutines.delay
import org.maplibre.android.style.layers.SymbolLayer
import androidx.compose.ui.draw.alpha
import app.pwdr.data.OsmRepository
import app.pwdr.data.PwdrDatabase
import app.pwdr.osm.OsmGeoJson
import app.pwdr.osm.WayKind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.layers.FillLayer
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.FeatureCollection
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.location.LocationComponentActivationOptions
import org.maplibre.android.location.LocationComponentOptions
import org.maplibre.android.location.modes.CameraMode
import org.maplibre.android.location.modes.RenderMode
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style

internal const val TRACK_CASING_LAYER = "track-casing"

// Mitte der Schweiz, als Startansicht ohne Standort.
private val SWITZERLAND = LatLng(46.8, 8.2)

private fun hasLocationPermission(context: Context): Boolean =
    ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
        PackageManager.PERMISSION_GRANTED

@Composable
fun MapScreen() {
    val context = LocalContext.current
    var permissionGranted by remember { mutableStateOf(hasLocationPermission(context)) }
    var permissionAsked by remember { mutableStateOf(false) }

    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { result ->
        permissionAsked = true
        permissionGranted = result[Manifest.permission.ACCESS_FINE_LOCATION] == true
    }

    var showResort by remember { mutableStateOf(false) }

    // Kartenansicht (Karte, Luftbild, grau) und Hangneigung, wird gemerkt
    val mapPrefs = remember { MapPrefs(context) }
    var base by remember { mutableStateOf(mapPrefs.base) }
    var slope by remember { mutableStateOf(mapPrefs.slope) }
    var avalanche by remember { mutableStateOf(mapPrefs.avalanche) }
    var avalancheRegion by remember { mutableStateOf<AvalancheRegion?>(null) }
    var showLayers by remember { mutableStateOf(false) }
    var showOffline by remember { mutableStateOf(false) }

    // Community-Meldungen (PLAN.md 5c, Phase 7)
    val authState by Social.authState.collectAsState()
    val reports by Social.reports.collectAsState()
    var mapRef by remember { mutableStateOf<MapLibreMap?>(null) }
    var showCompose by remember { mutableStateOf(false) }
    var selectedId by remember { mutableStateOf<String?>(null) }
    var notice by remember { mutableStateOf<String?>(null) }
    val signedIn = authState == AuthState.SIGNED_IN

    // Alle 60 s und beim Öffnen die Meldungen rund um den Standort laden (ohne Standort: Kartenmitte).
    LaunchedEffect(signedIn, mapRef) {
        val m = mapRef ?: return@LaunchedEffect
        if (!signedIn) return@LaunchedEffect
        while (true) {
            val p = reportCenter(m)
            if (p != null) Social.loadReports(p.latitude, p.longitude)
            delay(60_000)
        }
    }
    LaunchedEffect(notice) {
        if (notice != null) {
            delay(5_000)
            notice = null
        }
    }

    Box(Modifier.fillMaxSize()) {
        PwdrMap(
            locationEnabled = permissionGranted,
            base = base,
            slope = slope,
            avalanche = avalanche,
            onAvalancheTap = { avalancheRegion = it },
            onMapReady = { mapRef = it },
            onReportTap = { selectedId = it },
        )

        if (signedIn) {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .safeDrawingPadding()
                    .padding(12.dp)
                    .clickable {
                        val here = userLocation(mapRef)
                        if (here == null) notice = "Dein Standort ist noch nicht bekannt. Standort erlauben und kurz warten."
                        else showCompose = true
                    },
            ) {
                Text(
                    text = "Melden",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp),
                )
            }
        }

        notice?.let {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier.align(Alignment.BottomCenter).safeDrawingPadding().padding(bottom = 72.dp, start = 16.dp, end = 16.dp),
            ) {
                Text(it, Modifier.padding(12.dp), color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.bodyMedium)
            }
        }

        if (showCompose) {
            val here = userLocation(mapRef)
            if (here == null) showCompose = false else ReportComposeDialog(
                lat = here.latitude,
                lon = here.longitude,
                onDone = { error ->
                    showCompose = false
                    notice = error ?: "Meldung ist online."
                },
                onDismiss = { showCompose = false },
            )
        }
        selectedId?.let { id ->
            val report = reports.firstOrNull { it.id == id }
            val c = reportCenter(mapRef)
            if (report == null || c == null) selectedId = null else ReportDetailDialog(
                report = report,
                lat = c.latitude,
                lon = c.longitude,
                onResult = { error ->
                    if (error != null) notice = error
                    // Gelöscht oder ausgeblendet: der Dialog schliesst sich, wenn die Meldung aus der Liste verschwindet.
                },
                onDismiss = { selectedId = null },
            )
        }

        // Oben rechts: Gebietsseite (Lawinen, Wetter, Schnee, Webcams, PLAN.md 5d) und Kartenansicht
        Column(
            modifier = Modifier.align(Alignment.TopEnd).safeDrawingPadding().padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalAlignment = Alignment.End,
        ) {
            MapChip("Gebiet") { showResort = true }
            MapChip("Ansicht") { showLayers = true }
            MapChip("Offline") { showOffline = true }
        }

        if (showOffline) OfflineMapDialog(mapRef, base, slope) { showOffline = false }

        avalancheRegion?.let { AvalancheDialog(it) { avalancheRegion = null } }

        if (showLayers) {
            MapLayersDialog(
                base = base,
                slope = slope,
                avalanche = avalanche,
                onBase = { base = it; mapPrefs.base = it },
                onSlope = { slope = it; mapPrefs.slope = it },
                onAvalanche = { avalanche = it; mapPrefs.avalanche = it },
                onDismiss = { showLayers = false },
            )
        }

        if (!permissionGranted) {
            PermissionCard(
                denied = permissionAsked,
                onRequest = {
                    launcher.launch(
                        arrayOf(
                            Manifest.permission.ACCESS_FINE_LOCATION,
                            Manifest.permission.ACCESS_COARSE_LOCATION,
                        ),
                    )
                },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .safeDrawingPadding()
                    .padding(16.dp),
            )
        }

        FriendsLegend(
            Modifier
                .align(Alignment.BottomStart)
                .safeDrawingPadding()
                .padding(8.dp),
        )

        // Oben links, damit die Quellenangabe auf der hellen Karte lesbar bleibt
        // und nicht von der Berechtigungskarte verdeckt wird.
        Surface(
            shape = RoundedCornerShape(8.dp),
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
            modifier = Modifier
                .align(Alignment.TopStart)
                .safeDrawingPadding()
                .padding(8.dp),
        ) {
            Text(
                text = stringResource(R.string.map_attribution),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            )
        }

        if (showResort) ResortScreen(onBack = { showResort = false })
    }
}

@Composable
private fun MapChip(text: String, onClick: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f),
        modifier = Modifier.clickable(onClick = onClick),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
        )
    }
}

@Composable
private fun PermissionCard(
    denied: Boolean,
    onRequest: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = stringResource(R.string.location_permission_title),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = stringResource(
                    if (denied) R.string.location_permission_denied else R.string.location_permission_text,
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Button(onClick = onRequest) {
                Text(stringResource(R.string.location_permission_button))
            }
        }
    }
}

/** MapView, dessen Lebenszyklus an die Compose-Umgebung gebunden ist. */
@Composable
internal fun rememberMapViewWithLifecycle(): MapView {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val mapView = remember { MapView(context) }
    DisposableEffect(lifecycle, mapView) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> mapView.onStart()
                Lifecycle.Event.ON_RESUME -> mapView.onResume()
                Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                Lifecycle.Event.ON_STOP -> mapView.onStop()
                Lifecycle.Event.ON_DESTROY -> mapView.onDestroy()
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        // Der Lifecycle ist bereits gestartet, wenn die Composition entsteht.
        if (lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) mapView.onStart()
        if (lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) mapView.onResume()
        onDispose {
            lifecycle.removeObserver(observer)
        }
    }
    return mapView
}

/** Blendet Pisten und Lifte aus der lokalen OSM-Kopie ein und aktualisiert sie, wenn ein Gebiet nachgeladen wird. */
@Composable
internal fun OsmLayersEffect(style: Style?) {
    val context = LocalContext.current
    LaunchedEffect(style) {
        val st = style ?: return@LaunchedEffect
        val db = PwdrDatabase.get(context)
        db.osm().observeLoadTimes().collect {
            val (pistes, lifts) = withContext(Dispatchers.IO) {
                val ways = try {
                    OsmRepository(db).waysIn(-90.0, 90.0, -180.0, 180.0)
                } catch (e: Exception) {
                    emptyList()
                }
                OsmGeoJson.build(ways, WayKind.PISTE) to OsmGeoJson.build(ways, WayKind.LIFT)
            }
            addOsmLayers(st, pistes, lifts)
        }
    }
}

/**
 * Freunde als ihre Figur in Profilfarbe, blass wenn die Position älter als 60 s oder nur ungefähr ist.
 * Ungefähre Positionen bekommen zusätzlich einen Genauigkeitskreis.
 */
@Composable
internal fun FriendsLayerEffect(style: Style?) {
    val density = LocalContext.current.resources.displayMetrics.density
    val live by Social.live.collectAsState()
    val people by Social.people.collectAsState()
    val friends = remember(people) { people.map { it.friend } }
    val now by produceState(System.currentTimeMillis()) {
        while (true) {
            delay(10_000)
            value = System.currentTimeMillis()
        }
    }
    LaunchedEffect(style, live, friends, now) {
        val st = style ?: return@LaunchedEffect
        val markers = FriendsOnMap.markers(live, friends, now)
        markers.forEach { AvatarIcons.ensureInStyle(st, it.avatar, it.color, density) }
        val data = FeatureCollection.fromJson(FriendsOnMap.geoJson(markers))
        val circles = FeatureCollection.fromJson(FriendsOnMap.accuracyGeoJson(markers))
        val existing = st.getSourceAs<GeoJsonSource>("friends")
        if (existing != null) {
            existing.setGeoJson(data)
            st.getSourceAs<GeoJsonSource>("friends-accuracy")?.setGeoJson(circles)
            return@LaunchedEffect
        }
        st.addSource(GeoJsonSource("friends-accuracy", circles))
        st.addLayer(
            FillLayer("friends-accuracy-fill", "friends-accuracy").withProperties(
                PropertyFactory.fillColor(Expression.get("color")),
                PropertyFactory.fillOpacity(0.12f),
            ),
        )
        st.addLayer(
            LineLayer("friends-accuracy-line", "friends-accuracy").withProperties(
                PropertyFactory.lineColor(Expression.get("color")),
                PropertyFactory.lineOpacity(0.6f),
                PropertyFactory.lineWidth(1.5f),
                PropertyFactory.lineDasharray(arrayOf(2f, 2f)),
            ),
        )
        st.addSource(GeoJsonSource("friends", data))
        st.addLayer(
            SymbolLayer("friends-avatar", "friends").withProperties(
                PropertyFactory.iconImage(Expression.get("icon")),
                PropertyFactory.iconAllowOverlap(true),
                PropertyFactory.iconIgnorePlacement(true),
                PropertyFactory.iconOpacity(Expression.switchCase(Expression.get("dim"), Expression.literal(0.45f), Expression.literal(1f))),
            ),
        )
    }
}

/** Kleine Liste der sichtbaren Freunde mit Alter der Position. */
@Composable
internal fun FriendsLegend(modifier: Modifier = Modifier) {
    val live by Social.live.collectAsState()
    val people by Social.people.collectAsState()
    val friends = remember(people) { people.map { it.friend } }
    val now by produceState(System.currentTimeMillis()) {
        while (true) {
            delay(10_000)
            value = System.currentTimeMillis()
        }
    }
    val markers = FriendsOnMap.markers(live, friends, now)
    if (markers.isEmpty()) return
    Surface(modifier = modifier, shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f)) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            markers.forEach { m ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AvatarImage(m.avatar, m.color, 22.dp, Modifier.alpha(if (m.stale || m.coarse) 0.45f else 1f))
                    Text(
                        listOfNotNull(m.name, FriendsOnMap.stateText(m).takeIf { !m.stale }, FriendsOnMap.accuracyText(m), m.ageText)
                            .joinToString(" · "),
                        style = MaterialTheme.typography.labelMedium,
                        color = if (m.stale) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        }
    }
}

/** Pistenfarben wie auf Schweizer Pistenplänen. Lifte als gestrichelte dunkle Linie. */
private fun addOsmLayers(style: Style, pistesJson: String, liftsJson: String) {
    val existing = style.getSourceAs<GeoJsonSource>("pistes")
    if (existing != null) {
        existing.setGeoJson(FeatureCollection.fromJson(pistesJson))
        style.getSourceAs<GeoJsonSource>("lifts")?.setGeoJson(FeatureCollection.fromJson(liftsJson))
        return
    }
    style.addSource(GeoJsonSource("pistes", FeatureCollection.fromJson(pistesJson)))
    style.addSource(GeoJsonSource("lifts", FeatureCollection.fromJson(liftsJson)))
    val color = Expression.match(
        Expression.get("difficulty"),
        Expression.color(android.graphics.Color.parseColor("#7A7A7A")),
        Expression.stop("novice", Expression.color(android.graphics.Color.parseColor("#1E73FF"))),
        Expression.stop("easy", Expression.color(android.graphics.Color.parseColor("#1E73FF"))),
        Expression.stop("intermediate", Expression.color(android.graphics.Color.parseColor("#E5322D"))),
        Expression.stop("advanced", Expression.color(android.graphics.Color.parseColor("#111111"))),
        Expression.stop("expert", Expression.color(android.graphics.Color.parseColor("#111111"))),
        Expression.stop("freeride", Expression.color(android.graphics.Color.parseColor("#111111"))),
    )
    fun add(layer: LineLayer) {
        if (style.getLayer(TRACK_CASING_LAYER) != null) style.addLayerBelow(layer, TRACK_CASING_LAYER) else style.addLayer(layer)
    }
    add(
        LineLayer("pistes-casing", "pistes").withProperties(
            PropertyFactory.lineColor(android.graphics.Color.WHITE),
            PropertyFactory.lineWidth(6f),
            PropertyFactory.lineOpacity(0.7f),
            PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
            PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND),
        ).apply { minZoom = 11f },
    )
    add(
        LineLayer("pistes", "pistes").withProperties(
            PropertyFactory.lineColor(color),
            PropertyFactory.lineWidth(3.5f),
            PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
            PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND),
        ).apply { minZoom = 11f },
    )
    add(
        LineLayer("lifts", "lifts").withProperties(
            PropertyFactory.lineColor(android.graphics.Color.parseColor("#222222")),
            PropertyFactory.lineWidth(2.5f),
            PropertyFactory.lineDasharray(arrayOf(2f, 2f)),
        ).apply { minZoom = 11f },
    )
}

/** Eigener Standort, sofern die Standortanzeige der Karte läuft und eine Position kennt. */
@SuppressLint("MissingPermission")
private fun userLocation(map: MapLibreMap?): LatLng? = try {
    map?.locationComponent?.takeIf { it.isLocationComponentActivated }?.lastKnownLocation
        ?.let { LatLng(it.latitude, it.longitude) }
} catch (e: Exception) {
    null
}

/** Mitte für die Abfrage der Meldungen: eigener Standort, sonst die Kartenmitte (nur wenn schon hineingezoomt). */
private fun reportCenter(map: MapLibreMap?): LatLng? {
    map ?: return null
    userLocation(map)?.let { return it }
    return if (map.cameraPosition.zoom >= 9.0) map.cameraPosition.target else null
}

@SuppressLint("MissingPermission")
@Composable
private fun PwdrMap(
    locationEnabled: Boolean,
    base: BaseMap,
    slope: Boolean,
    avalanche: Boolean,
    onMapReady: (MapLibreMap) -> Unit,
    onReportTap: (String) -> Unit,
    onAvalancheTap: (AvalancheRegion) -> Unit,
) {
    val context = LocalContext.current
    val mapView = rememberMapViewWithLifecycle()
    var map by remember { mutableStateOf<MapLibreMap?>(null) }
    var style by remember { mutableStateOf<Style?>(null) }
    var cameraMoved by remember { mutableStateOf(false) }

    AndroidView(
        modifier = Modifier.fillMaxSize(),
        factory = {
            mapView.apply {
                onCreate(null)
                getMapAsync { m ->
                    m.uiSettings.isAttributionEnabled = false
                    m.uiSettings.isLogoEnabled = false
                    m.cameraPosition = CameraPosition.Builder()
                        .target(SWITZERLAND)
                        .zoom(7.0)
                        .build()
                    m.setStyle(Style.Builder().fromJson(SwisstopoStyle.json(base, slope))) { s ->
                        style = s
                    }
                    m.addOnMapClickListener { latLng ->
                        val id = reportIdAt(m, latLng)
                        if (id != null) {
                            onReportTap(id)
                            true
                        } else {
                            // Meldungen haben Vorrang, danach die Lawinenregion (nur wenn die Ebene an ist).
                            val region = avalancheAt(m, latLng)
                            if (region != null) onAvalancheTap(region)
                            region != null
                        }
                    }
                    map = m
                    onMapReady(m)
                }
            }
        },
    )

    OsmLayersEffect(style)
    ReportsLayerEffect(style)
    FriendsLayerEffect(style)
    val profile by Social.profile.collectAsState()
    val density = context.resources.displayMetrics.density
    // Eigene Position als eigene Figur, sobald ein Profil da ist. Ohne Profil bleibt der übliche Punkt.
    fun locationOptions(s: Style): LocationComponentOptions {
        val b = LocationComponentOptions.builder(context).pulseEnabled(true)
        profile?.let { pr ->
            val name = AvatarIcons.ensureInStyle(s, pr.avatar, pr.color, density)
            b.foregroundName(name).foregroundStaleName(name)
        }
        return b.build()
    }
    LaunchedEffect(map, style, profile?.avatar, profile?.color) {
        val m = map ?: return@LaunchedEffect
        val s = style ?: return@LaunchedEffect
        if (m.locationComponent.isLocationComponentActivated) m.locationComponent.applyStyle(locationOptions(s))
    }
    LaunchedEffect(style, base, slope) { style?.let { applyBaseMap(it, base, slope) } }
    LaunchedEffect(style, avalanche) { style?.let { applyAvalanche(it, avalanche) } }

    // Standort-Punkt aktivieren, sobald Berechtigung und Stil vorhanden sind.
    DisposableEffect(map, style, locationEnabled) {
        val m = map
        val s = style
        if (m != null && s != null && locationEnabled) {
            val options = LocationComponentActivationOptions.builder(context, s)
                .locationComponentOptions(locationOptions(s))
                .useDefaultLocationEngine(true)
                .build()
            m.locationComponent.apply {
                activateLocationComponent(options)
                isLocationComponentEnabled = true
                renderMode = RenderMode.COMPASS
                cameraMode = CameraMode.NONE
                lastKnownLocation?.let { loc ->
                    if (!cameraMoved) {
                        m.animateCamera(
                            CameraUpdateFactory.newLatLngZoom(LatLng(loc.latitude, loc.longitude), 13.0),
                        )
                        cameraMoved = true
                    }
                }
            }
        }
        onDispose { }
    }
}
