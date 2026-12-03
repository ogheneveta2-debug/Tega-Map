package com.example.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.drawable.BitmapDrawable
import android.view.MotionEvent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.domain.model.CustomPin
import com.example.domain.model.GeoMath
import com.example.domain.model.GeoPointData
import com.example.domain.model.LiveLocationShare
import com.example.domain.model.MapLayerType
import com.example.domain.model.PoiPlace
import com.example.domain.model.RouteOption
import com.example.domain.model.RouteWeatherCheckpoint
import com.example.domain.model.SavedPlace
import com.example.domain.model.SelectedLocationDetails
import com.example.domain.model.ToolMode
import com.example.domain.model.TravelMode
import com.example.domain.model.WeatherAlertSeverity
import com.example.domain.model.WeatherOverlayType
import com.example.domain.model.WeatherReport
import com.example.domain.model.WmoCodeMapper
import com.example.services.GpsReading
import com.example.services.OsmTileSources
import com.example.ui.theme.MeasureAccentColor
import com.example.ui.theme.RouteAlternativeColor
import com.example.ui.theme.RouteCyclingColor
import com.example.ui.theme.RouteDrivingColor
import com.example.ui.theme.RouteWalkingColor
import com.example.ui.viewmodel.MapCameraRequest
import org.osmdroid.events.MapEventsReceiver
import org.osmdroid.events.MapListener
import org.osmdroid.events.ScrollEvent
import org.osmdroid.events.ZoomEvent
import org.osmdroid.tileprovider.MapTileProviderBasic
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.CustomZoomButtonsController
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.MapEventsOverlay
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polygon
import org.osmdroid.views.overlay.Polyline
import org.osmdroid.views.overlay.ScaleBarOverlay
import org.osmdroid.views.overlay.TilesOverlay
import org.osmdroid.views.overlay.gestures.RotationGestureOverlay

@Composable
fun OsmMapView(
    modifier: Modifier = Modifier,
    initialCenter: GeoPointData,
    initialZoom: Double,
    cameraRequest: MapCameraRequest?,
    activeLayer: MapLayerType,
    weatherOverlay: WeatherOverlayType,
    rainRadarFrame: Pair<String, String>?,
    mapRotationEnabled: Boolean,
    showScaleBar: Boolean,
    gpsReading: GpsReading?,
    selectedLocation: SelectedLocationDetails?,
    pois: List<PoiPlace>,
    savedPlaces: List<SavedPlace>,
    customPins: List<CustomPin>,
    routeOptions: List<RouteOption>,
    selectedRouteIndex: Int,
    toolMode: ToolMode,
    measurePoints: List<GeoPointData>,
    friendLiveLocations: List<LiveLocationShare> = emptyList(),
    routeWeatherCheckpoints: List<RouteWeatherCheckpoint> = emptyList(),
    communityReports: List<com.example.domain.model.CommunityReport> = emptyList(),
    userLocationWeather: WeatherReport? = null,
    useFahrenheit: Boolean = false,
    onSingleTap: (GeoPointData) -> Unit,
    onLongPress: (GeoPointData) -> Unit,
    onViewportChanged: (GeoPointData, Double) -> Unit,
    onUserTouchGesture: () -> Unit,
    onPoiClick: (PoiPlace) -> Unit,
    onCustomPinMoved: (Long, GeoPointData) -> Unit,
    onFriendLocationClick: (LiveLocationShare) -> Unit = {},
    onCommunityReportClick: (com.example.domain.model.CommunityReport) -> Unit = {},
    onWeatherMarkerClick: () -> Unit = {}
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val currentOnSingleTap by rememberUpdatedState(onSingleTap)
    val currentOnLongPress by rememberUpdatedState(onLongPress)
    val currentOnViewportChanged by rememberUpdatedState(onViewportChanged)
    val currentOnUserTouch by rememberUpdatedState(onUserTouchGesture)
    val currentOnPoiClick by rememberUpdatedState(onPoiClick)
    val currentOnPinMoved by rememberUpdatedState(onCustomPinMoved)
    val currentOnFriendClick by rememberUpdatedState(onFriendLocationClick)
    val currentOnCommunityReportClick by rememberUpdatedState(onCommunityReportClick)
    val currentOnWeatherMarkerClick by rememberUpdatedState(onWeatherMarkerClick)

    var lastAppliedLayer by remember { mutableStateOf<MapLayerType?>(null) }
    var lastAppliedCameraId by remember { mutableLongStateOf(-1L) }

    val mapView = remember {
        MapView(context).apply {
            setMultiTouchControls(true)
            zoomController.setVisibility(CustomZoomButtonsController.Visibility.NEVER)
            isHorizontalMapRepetitionEnabled = true
            isVerticalMapRepetitionEnabled = false
            minZoomLevel = 2.5
            maxZoomLevel = 19.5
            setTileSource(OsmTileSources.forLayer(activeLayer))
            controller.setZoom(initialZoom)
            controller.setCenter(GeoPoint(initialCenter.latitude, initialCenter.longitude))
            lastAppliedLayer = activeLayer
        }
    }

    val markerIcons = remember(context) { MarkerIconFactory(context) }

    DisposableEffect(lifecycleOwner, mapView) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> mapView.onResume()
                Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            mapView.onDetach()
        }
    }

    AndroidView(
        modifier = modifier,
        factory = {
            mapView.addMapListener(object : MapListener {
                override fun onScroll(event: ScrollEvent?): Boolean {
                    val c = mapView.mapCenter
                    currentOnViewportChanged(GeoPointData(c.latitude, c.longitude), mapView.zoomLevelDouble)
                    return false
                }

                override fun onZoom(event: ZoomEvent?): Boolean {
                    val c = mapView.mapCenter
                    currentOnViewportChanged(GeoPointData(c.latitude, c.longitude), mapView.zoomLevelDouble)
                    return false
                }
            })
            mapView.setOnTouchListener { _, event ->
                if (event.actionMasked == MotionEvent.ACTION_MOVE) {
                    currentOnUserTouch()
                }
                false
            }
            mapView
        },
        update = { mv ->
            // 1. Switch tile layer without resetting viewport or active route
            if (lastAppliedLayer != activeLayer) {
                mv.setTileSource(OsmTileSources.forLayer(activeLayer))
                lastAppliedLayer = activeLayer
            }

            // 2. Apply camera animation only when a new camera request arrives
            if (cameraRequest != null && cameraRequest.requestId != lastAppliedCameraId) {
                lastAppliedCameraId = cameraRequest.requestId
                mv.controller.animateTo(
                    GeoPoint(cameraRequest.center.latitude, cameraRequest.center.longitude),
                    cameraRequest.zoom,
                    450L
                )
            }

            // 3. Rebuild overlays cleanly
            mv.overlays.clear()

            // Optional Weather Radar Overlay
            if ((weatherOverlay == WeatherOverlayType.RAIN_RADAR ||
                    weatherOverlay == WeatherOverlayType.PRECIP_CLOUD) &&
                rainRadarFrame != null
            ) {
                val radarSource = OsmTileSources.rainViewerOverlaySource(
                    rainRadarFrame.first,
                    rainRadarFrame.second
                )
                val tileProvider = MapTileProviderBasic(context, radarSource)
                val radarOverlay = TilesOverlay(tileProvider, context).apply {
                    loadingBackgroundColor = Color.TRANSPARENT
                    loadingLineColor = Color.TRANSPARENT
                    setColorFilter(
                        android.graphics.PorterDuffColorFilter(
                            Color.argb(175, 255, 255, 255),
                            android.graphics.PorterDuff.Mode.MULTIPLY
                        )
                    )
                }
                mv.overlays.add(radarOverlay)
            }

            // Map Tap / Long-press Receiver
            mv.overlays.add(
                MapEventsOverlay(object : MapEventsReceiver {
                    override fun singleTapConfirmedHelper(p: GeoPoint?): Boolean {
                        p?.let { currentOnSingleTap(GeoPointData(it.latitude, it.longitude)) }
                        return true
                    }

                    override fun longPressHelper(p: GeoPoint?): Boolean {
                        p?.let { currentOnLongPress(GeoPointData(it.latitude, it.longitude)) }
                        return true
                    }
                })
            )

            // Rotation Gesture Overlay
            if (mapRotationEnabled) {
                mv.overlays.add(RotationGestureOverlay(mv).apply { isEnabled = true })
            }

            // Scale Bar
            if (showScaleBar) {
                mv.overlays.add(
                    ScaleBarOverlay(mv).apply {
                        setAlignBottom(false)
                        setScaleBarOffset(28, 28)
                    }
                )
            }

            // Alternative Routes first (under primary)
            routeOptions.forEachIndexed { idx, option ->
                if (idx != selectedRouteIndex && option.geometry.size >= 2) {
                    mv.overlays.add(
                        Polyline(mv).apply {
                            setPoints(option.geometry.map { GeoPoint(it.latitude, it.longitude) })
                            outlinePaint.color = RouteAlternativeColor.toArgb()
                            outlinePaint.strokeWidth = 10f
                            outlinePaint.alpha = 175
                        }
                    )
                }
            }

            // Active Route
            val activeRoute = routeOptions.getOrNull(selectedRouteIndex)
            if (activeRoute != null && activeRoute.geometry.size >= 2) {
                val routeColor = when (activeRoute.mode) {
                    TravelMode.DRIVING -> RouteDrivingColor
                    TravelMode.WALKING -> RouteWalkingColor
                    TravelMode.CYCLING -> RouteCyclingColor
                }
                mv.overlays.add(
                    Polyline(mv).apply {
                        setPoints(activeRoute.geometry.map { GeoPoint(it.latitude, it.longitude) })
                        outlinePaint.color = routeColor.toArgb()
                        outlinePaint.strokeWidth = 15f
                        outlinePaint.strokeCap = Paint.Cap.ROUND
                        outlinePaint.strokeJoin = Paint.Join.ROUND
                    }
                )
                activeRoute.waypoints.forEachIndexed { wpIdx, wp ->
                    mv.overlays.add(
                        Marker(mv).apply {
                            position = GeoPoint(wp.point.latitude, wp.point.longitude)
                            title = wp.label
                            setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                            icon = when (wpIdx) {
                                0 -> markerIcons.dot(Color.parseColor("#10B981"), 26)
                                activeRoute.waypoints.lastIndex -> markerIcons.pin(Color.parseColor("#EF4444"))
                                else -> markerIcons.dot(Color.parseColor("#F59E0B"), 24)
                            }
                        }
                    )
                }

                // Route Weather Hazard Checkpoints (Open-Meteo)
                routeWeatherCheckpoints.filter { it.isUnfavorable }.forEach { cp ->
                    mv.overlays.add(
                        Marker(mv).apply {
                            position = GeoPoint(cp.point.latitude, cp.point.longitude)
                            title = "${cp.conditionTitle} (${cp.etaLabel})"
                            snippet = cp.hazardReason ?: cp.checkpointLabel
                            setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                            val colorHex = if (cp.severity == WeatherAlertSeverity.SEVERE) "#DC2626" else "#F59E0B"
                            icon = markerIcons.dot(Color.parseColor(colorHex), 28)
                        }
                    )
                }
            }

            // Measurement Polyline / Polygon
            if (measurePoints.isNotEmpty()) {
                if (toolMode == ToolMode.MEASURE_AREA && measurePoints.size >= 3) {
                    mv.overlays.add(
                        Polygon(mv).apply {
                            points = measurePoints.map { GeoPoint(it.latitude, it.longitude) }
                            fillPaint.color = Color.argb(65, 236, 72, 153)
                            outlinePaint.color = MeasureAccentColor.toArgb()
                            outlinePaint.strokeWidth = 7f
                        }
                    )
                } else if (measurePoints.size >= 2) {
                    mv.overlays.add(
                        Polyline(mv).apply {
                            setPoints(measurePoints.map { GeoPoint(it.latitude, it.longitude) })
                            outlinePaint.color = MeasureAccentColor.toArgb()
                            outlinePaint.strokeWidth = 8f
                        }
                    )
                }
                measurePoints.forEachIndexed { idx, pt ->
                    mv.overlays.add(
                        Marker(mv).apply {
                            position = GeoPoint(pt.latitude, pt.longitude)
                            title = "Point ${idx + 1}"
                            setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                            icon = markerIcons.dot(MeasureAccentColor.toArgb(), 22)
                        }
                    )
                }
            }

            // Saved Places markers
            savedPlaces.forEach { place ->
                mv.overlays.add(
                    Marker(mv).apply {
                        position = GeoPoint(place.latitude, place.longitude)
                        title = place.name
                        snippet = place.folderName
                        setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                        icon = markerIcons.dot(Color.parseColor("#F59E0B"), 22)
                    }
                )
            }

            // Custom Draggable Pins
            customPins.forEach { pin ->
                mv.overlays.add(
                    Marker(mv).apply {
                        position = GeoPoint(pin.latitude, pin.longitude)
                        title = pin.title
                        snippet = pin.note
                        isDraggable = true
                        setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                        val parsedColor = runCatching { Color.parseColor(pin.colorHex) }
                            .getOrDefault(Color.parseColor("#007B83"))
                        icon = markerIcons.pin(parsedColor)
                        setOnMarkerDragListener(object : Marker.OnMarkerDragListener {
                            override fun onMarkerDrag(marker: Marker?) = Unit
                            override fun onMarkerDragStart(marker: Marker?) = Unit
                            override fun onMarkerDragEnd(marker: Marker?) {
                                val pos = marker?.position ?: return
                                currentOnPinMoved(pin.id, GeoPointData(pos.latitude, pos.longitude))
                            }
                        })
                    }
                )
            }

            // Discover POI Markers
            pois.take(35).forEach { poi ->
                mv.overlays.add(
                    Marker(mv).apply {
                        position = GeoPoint(poi.point.latitude, poi.point.longitude)
                        title = poi.name
                        snippet = poi.address
                        setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                        icon = markerIcons.dot(Color.parseColor("#2563EB"), 24)
                        setOnMarkerClickListener { _, _ ->
                            currentOnPoiClick(poi)
                            true
                        }
                    }
                )
            }

            // Selected Location Marker
            if (selectedLocation != null) {
                mv.overlays.add(
                    Marker(mv).apply {
                        position = GeoPoint(selectedLocation.point.latitude, selectedLocation.point.longitude)
                        title = selectedLocation.title
                        snippet = selectedLocation.subtitle
                        setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                        icon = markerIcons.pin(Color.parseColor("#007B83"))
                    }
                )
            }

            // Live Friend Location Markers (from Tega's Connect)
            friendLiveLocations.forEach { share ->
                val friendGeo = GeoPoint(share.latitude, share.longitude)
                val accRadius = share.accuracyMeters.coerceIn(10.0, 200.0)
                mv.overlays.add(
                    Polygon(mv).apply {
                        points = Polygon.pointsAsCircle(friendGeo, accRadius)
                        fillPaint.color = Color.argb(38, 16, 185, 129)
                        outlinePaint.color = Color.argb(135, 16, 185, 129)
                        outlinePaint.strokeWidth = 2.5f
                    }
                )
                val initials = share.ownerName.trim().split(Regex("\\s+")).take(2)
                    .mapNotNull { it.firstOrNull()?.uppercaseChar() }
                    .joinToString("")
                    .ifBlank { "F" }
                mv.overlays.add(
                    Marker(mv).apply {
                        position = friendGeo
                        title = "${share.ownerName} (Live)"
                        snippet = "Tap for directions, chat, or call"
                        setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                        icon = markerIcons.friendBeacon(initials)
                        setOnMarkerClickListener { _, _ ->
                            currentOnFriendClick(share)
                            true
                        }
                    }
                )
            }

            // Community Road Incidents & Hazards
            communityReports.filter { !it.isExpired() }.forEach { report ->
                val geo = GeoPoint(report.latitude, report.longitude)
                mv.overlays.add(
                    Marker(mv).apply {
                        position = geo
                        title = "${report.incidentType.label} (${report.minutesAgo()}m ago)"
                        snippet = "${report.note} • Confirmed by ${report.confirmCount} driver(s)"
                        setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                        icon = markerIcons.incidentBadge(report.incidentType)
                        setOnMarkerClickListener { _, _ ->
                            currentOnCommunityReportClick(report)
                            true
                        }
                    }
                )
            }

            // Current GPS Location Puck + Accuracy Circle
            if (gpsReading != null) {
                val gpsGeo = GeoPoint(gpsReading.point.latitude, gpsReading.point.longitude)
                val accuracyRadius = gpsReading.accuracyMeters.toDouble().coerceIn(10.0, 250.0)
                mv.overlays.add(
                    Polygon(mv).apply {
                        points = Polygon.pointsAsCircle(gpsGeo, accuracyRadius)
                        fillPaint.color = Color.argb(42, 37, 99, 235)
                        outlinePaint.color = Color.argb(120, 37, 99, 235)
                        outlinePaint.strokeWidth = 2f
                    }
                )
                mv.overlays.add(
                    Marker(mv).apply {
                        position = gpsGeo
                        title = "Your Location"
                        setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                        icon = markerIcons.gpsPuck()
                    }
                )
            }

            // Open-Meteo Live Weather & Precipitation Layer at User's Location
            if (weatherOverlay != WeatherOverlayType.NONE && userLocationWeather != null) {
                val weatherPoint = gpsReading?.point ?: userLocationWeather.point
                val weatherGeo = GeoPoint(weatherPoint.latitude, weatherPoint.longitude)
                val accentRgb = when {
                    WmoCodeMapper.isStormCode(userLocationWeather.weatherCode) -> Triple(124, 58, 237)
                    WmoCodeMapper.isSnowCode(userLocationWeather.weatherCode) -> Triple(56, 189, 248)
                    WmoCodeMapper.isPrecipitationCode(userLocationWeather.weatherCode) ||
                        userLocationWeather.precipitationMm > 0.0 -> Triple(2, 132, 199)
                    userLocationWeather.weatherCode in listOf(2, 3, 45, 48) -> Triple(100, 116, 139)
                    else -> Triple(245, 158, 11)
                }
                mv.overlays.add(
                    Polygon(mv).apply {
                        points = Polygon.pointsAsCircle(weatherGeo, 450.0)
                        fillPaint.color = Color.argb(28, accentRgb.first, accentRgb.second, accentRgb.third)
                        outlinePaint.color = Color.argb(115, accentRgb.first, accentRgb.second, accentRgb.third)
                        outlinePaint.strokeWidth = 2.5f
                    }
                )
                val tempText = GeoMath.formatTemperature(
                    userLocationWeather.temperatureCelsius,
                    useFahrenheit
                )
                val precipText = WmoCodeMapper.formatMapPrecipSummary(
                    precipitationMm = userLocationWeather.precipitationMm,
                    rainProbabilityPercent = userLocationWeather.rainProbabilityPercent,
                    weatherCode = userLocationWeather.weatherCode
                )
                mv.overlays.add(
                    Marker(mv).apply {
                        position = weatherGeo
                        title = "${userLocationWeather.locationLabel}: ${userLocationWeather.conditionTitle}"
                        snippet = "$tempText • $precipText"
                        setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                        icon = markerIcons.weatherBadge(
                            tempText = tempText,
                            precipText = precipText,
                            weatherCode = userLocationWeather.weatherCode,
                            isDay = userLocationWeather.isDay,
                            precipitationMm = userLocationWeather.precipitationMm,
                            rainProbabilityPercent = userLocationWeather.rainProbabilityPercent
                        )
                        setOnMarkerClickListener { _, _ ->
                            currentOnWeatherMarkerClick()
                            true
                        }
                    }
                )
            }

            mv.invalidate()
        }
    )
}

private class MarkerIconFactory(private val context: Context) {
    private val cache = mutableMapOf<String, BitmapDrawable>()

    fun dot(color: Int, sizePx: Int): BitmapDrawable {
        val key = "dot_${color}_$sizePx"
        return cache.getOrPut(key) {
            val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)
            val r = sizePx / 2f
            val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                this.color = Color.WHITE
                style = Paint.Style.FILL
            }
            val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                this.color = color
                style = Paint.Style.FILL
            }
            canvas.drawCircle(r, r, r - 1f, borderPaint)
            canvas.drawCircle(r, r, r - 4f, fillPaint)
            BitmapDrawable(context.resources, bmp)
        }
    }

    fun gpsPuck(): BitmapDrawable {
        return cache.getOrPut("gps_puck") {
            val size = 40
            val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)
            val r = size / 2f
            val haloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(70, 37, 99, 235)
            }
            val whitePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
            }
            val corePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#2563EB")
            }
            canvas.drawCircle(r, r, r, haloPaint)
            canvas.drawCircle(r, r, r * 0.65f, whitePaint)
            canvas.drawCircle(r, r, r * 0.45f, corePaint)
            BitmapDrawable(context.resources, bmp)
        }
    }

    fun pin(color: Int): BitmapDrawable {
        val key = "pin_$color"
        return cache.getOrPut(key) {
            val w = 44
            val h = 58
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                this.color = color
                style = Paint.Style.FILL
            }
            val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                this.color = Color.WHITE
                style = Paint.Style.STROKE
                strokeWidth = 3f
            }
            val cx = w / 2f
            val cy = w / 2f
            val radius = (w / 2f) - 4f
            canvas.drawCircle(cx, cy, radius, paint)
            canvas.drawCircle(cx, cy, radius, stroke)
            val path = android.graphics.Path().apply {
                moveTo(cx - radius * 0.6f, cy + radius * 0.5f)
                lineTo(cx, h - 3f)
                lineTo(cx + radius * 0.6f, cy + radius * 0.5f)
                close()
            }
            canvas.drawPath(path, paint)
            val inner = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                this.color = Color.WHITE
            }
            canvas.drawCircle(cx, cy, radius * 0.36f, inner)
            BitmapDrawable(context.resources, bmp)
        }
    }

    fun friendBeacon(initials: String): BitmapDrawable {
        val safeInitials = initials.take(2).ifBlank { "F" }
        return cache.getOrPut("friend_$safeInitials") {
            val size = 64
            val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)
            val r = size / 2f
            val haloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(72, 16, 185, 129)
            }
            val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
            }
            val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#0D9488")
            }
            val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = 22f
                isFakeBoldText = true
                textAlign = Paint.Align.CENTER
            }
            canvas.drawCircle(r, r, r, haloPaint)
            canvas.drawCircle(r, r, r * 0.78f, borderPaint)
            canvas.drawCircle(r, r, r * 0.68f, fillPaint)
            val textY = r - (textPaint.descent() + textPaint.ascent()) / 2f
            canvas.drawText(safeInitials, r, textY, textPaint)
            BitmapDrawable(context.resources, bmp)
        }
    }

    fun incidentBadge(type: com.example.domain.model.CommunityIncidentType): BitmapDrawable {
        return cache.getOrPut("incident_${type.name}") {
            val size = 52
            val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)
            val r = size / 2f
            val baseColor = runCatching { Color.parseColor(type.colorHex) }.getOrDefault(Color.RED)
            val haloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(85, Color.red(baseColor), Color.green(baseColor), Color.blue(baseColor))
            }
            val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
            }
            val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = baseColor
            }
            val symbolPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = 22f
                isFakeBoldText = true
                textAlign = Paint.Align.CENTER
            }
            canvas.drawCircle(r, r, r, haloPaint)
            canvas.drawCircle(r, r, r * 0.80f, borderPaint)
            canvas.drawCircle(r, r, r * 0.68f, fillPaint)
            val symbol = when (type) {
                com.example.domain.model.CommunityIncidentType.TRAFFIC_JAM -> "!"
                com.example.domain.model.CommunityIncidentType.ACCIDENT -> "X"
                com.example.domain.model.CommunityIncidentType.ROAD_CLOSURE -> "—"
                com.example.domain.model.CommunityIncidentType.HAZARD -> "▲"
                com.example.domain.model.CommunityIncidentType.FLOOD -> "~"
                com.example.domain.model.CommunityIncidentType.POLICE_CHECK -> "P"
                com.example.domain.model.CommunityIncidentType.CONSTRUCTION -> "C"
            }
            val textY = r - (symbolPaint.descent() + symbolPaint.ascent()) / 2f
            canvas.drawText(symbol, r, textY, symbolPaint)
            BitmapDrawable(context.resources, bmp)
        }
    }

    fun weatherBadge(
        tempText: String,
        precipText: String,
        weatherCode: Int,
        isDay: Boolean,
        precipitationMm: Double,
        rainProbabilityPercent: Int
    ): BitmapDrawable {
        val key = "weather_${tempText}_${precipText}_${weatherCode}_$isDay"
        if (cache.size > 64 && !cache.containsKey(key)) {
            cache.clear()
        }
        return cache.getOrPut(key) {
            val density = context.resources.displayMetrics.density.coerceIn(1.5f, 4f)
            fun dp(v: Float): Float = v * density

            val tempPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = dp(14.5f)
                isFakeBoldText = true
            }
            val precipPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#7DD3FC")
                textSize = dp(10.5f)
                isFakeBoldText = true
            }

            val tempW = tempPaint.measureText(tempText)
            val precipW = precipPaint.measureText(precipText)
            val dropSpace = dp(11f)
            val textBlockW = maxOf(tempW, dropSpace + precipW)

            val padH = dp(10f)
            val iconCircleD = dp(32f)
            val gapAfterIcon = dp(8f)
            val cardW = (padH + iconCircleD + gapAfterIcon + textBlockW + padH).toInt().coerceAtLeast(dp(120f).toInt())
            val cardH = dp(48f).toInt()
            val pointerH = dp(9f)
            val gpsClearance = dp(20f)
            val totalH = (cardH + pointerH + gpsClearance).toInt()

            val bmp = Bitmap.createBitmap(cardW, totalH, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)

            val accentColor = when {
                WmoCodeMapper.isStormCode(weatherCode) -> Color.parseColor("#8B5CF6")
                WmoCodeMapper.isSnowCode(weatherCode) -> Color.parseColor("#38BDF8")
                WmoCodeMapper.isPrecipitationCode(weatherCode) || precipitationMm > 0.0 -> Color.parseColor("#0EA5E9")
                weatherCode in listOf(2, 3, 45, 48) -> Color.parseColor("#94A3B8")
                else -> Color.parseColor("#F59E0B")
            }

            val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(80, 15, 23, 42)
                style = Paint.Style.FILL
            }
            val cardPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(242, 15, 23, 42)
                style = Paint.Style.FILL
            }
            val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = accentColor
                style = Paint.Style.STROKE
                strokeWidth = dp(1.8f)
            }

            val radius = dp(16f)
            val shadowOffset = dp(2f)
            val rect = android.graphics.RectF(dp(1.5f), dp(1.5f), cardW - dp(1.5f), cardH.toFloat())
            val shadowRect = android.graphics.RectF(
                rect.left,
                rect.top + shadowOffset,
                rect.right,
                rect.bottom + shadowOffset
            )
            canvas.drawRoundRect(shadowRect, radius, radius, shadowPaint)
            canvas.drawRoundRect(rect, radius, radius, cardPaint)
            canvas.drawRoundRect(rect, radius, radius, borderPaint)

            // Bottom pointer triangle pointing down toward GPS puck
            val cx = cardW / 2f
            val pointerPath = android.graphics.Path().apply {
                moveTo(cx - dp(6.5f), cardH - dp(1f))
                lineTo(cx, cardH + pointerH)
                lineTo(cx + dp(6.5f), cardH - dp(1f))
                close()
            }
            canvas.drawPath(pointerPath, cardPaint)

            // Left circular icon badge
            val iconCx = padH + iconCircleD / 2f
            val iconCy = (rect.top + rect.bottom) / 2f
            val iconBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(46, Color.red(accentColor), Color.green(accentColor), Color.blue(accentColor))
            }
            canvas.drawCircle(iconCx, iconCy, iconCircleD / 2f, iconBgPaint)

            drawWeatherConditionGlyph(
                canvas = canvas,
                cx = iconCx,
                cy = iconCy,
                radius = iconCircleD * 0.34f,
                weatherCode = weatherCode,
                isDay = isDay,
                hasPrecip = precipitationMm > 0.0 || rainProbabilityPercent >= 40,
                dp = ::dp
            )

            // Right text block: Temperature (top) + Precip droplet & text (bottom)
            val textX = padH + iconCircleD + gapAfterIcon
            val tempY = rect.top + dp(20f)
            canvas.drawText(tempText, textX, tempY, tempPaint)

            val precipY = rect.top + dp(36f)
            // Small cyan raindrop glyph next to precipitation summary
            val dropCx = textX + dp(4f)
            val dropCy = precipY - dp(3.5f)
            val dropPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#38BDF8")
                style = Paint.Style.FILL
            }
            val dropPath = android.graphics.Path().apply {
                moveTo(dropCx, dropCy - dp(4.5f))
                lineTo(dropCx + dp(3.3f), dropCy + dp(0.5f))
                lineTo(dropCx - dp(3.3f), dropCy + dp(0.5f))
                close()
            }
            canvas.drawPath(dropPath, dropPaint)
            canvas.drawCircle(dropCx, dropCy + dp(1.2f), dp(3.2f), dropPaint)

            canvas.drawText(precipText, textX + dropSpace, precipY, precipPaint)

            BitmapDrawable(context.resources, bmp)
        }
    }

    private fun drawWeatherConditionGlyph(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        radius: Float,
        weatherCode: Int,
        isDay: Boolean,
        hasPrecip: Boolean,
        dp: (Float) -> Float
    ) {
        val sunPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#FBBF24")
            style = Paint.Style.FILL
        }
        val rayPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#FBBF24")
            style = Paint.Style.STROKE
            strokeWidth = dp(1.6f)
            strokeCap = Paint.Cap.ROUND
        }
        val cloudPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#E2E8F0")
            style = Paint.Style.FILL
        }
        val rainPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#38BDF8")
            style = Paint.Style.STROKE
            strokeWidth = dp(1.8f)
            strokeCap = Paint.Cap.ROUND
        }
        val snowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#BAE6FD")
            style = Paint.Style.FILL
        }
        val boltPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#FDE047")
            style = Paint.Style.FILL
        }

        when {
            weatherCode in listOf(0, 1) -> {
                if (isDay) {
                    val sunR = radius * 0.56f
                    canvas.drawCircle(cx, cy, sunR, sunPaint)
                    for (angleDeg in 0 until 360 step 45) {
                        val rad = Math.toRadians(angleDeg.toDouble())
                        val x1 = cx + (sunR + dp(2.2f)) * kotlin.math.cos(rad).toFloat()
                        val y1 = cy + (sunR + dp(2.2f)) * kotlin.math.sin(rad).toFloat()
                        val x2 = cx + (sunR + dp(4.5f)) * kotlin.math.cos(rad).toFloat()
                        val y2 = cy + (sunR + dp(4.5f)) * kotlin.math.sin(rad).toFloat()
                        canvas.drawLine(x1, y1, x2, y2, rayPaint)
                    }
                } else {
                    val moonPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = Color.parseColor("#FDE68A")
                        style = Paint.Style.FILL
                    }
                    canvas.drawCircle(cx, cy, radius * 0.65f, moonPaint)
                    val cutout = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = Color.rgb(22, 33, 52)
                        style = Paint.Style.FILL
                    }
                    canvas.drawCircle(cx + radius * 0.34f, cy - radius * 0.22f, radius * 0.55f, cutout)
                }
            }
            weatherCode == 2 -> {
                if (isDay) {
                    canvas.drawCircle(cx - radius * 0.28f, cy - radius * 0.28f, radius * 0.42f, sunPaint)
                }
                drawCloudShape(canvas, cx + radius * 0.08f, cy + radius * 0.14f, radius * 0.85f, cloudPaint)
            }
            WmoCodeMapper.isStormCode(weatherCode) -> {
                drawCloudShape(canvas, cx, cy - radius * 0.18f, radius * 0.88f, cloudPaint)
                val bolt = android.graphics.Path().apply {
                    moveTo(cx + dp(1f), cy + dp(0.5f))
                    lineTo(cx - dp(3f), cy + dp(5f))
                    lineTo(cx, cy + dp(5f))
                    lineTo(cx - dp(1.5f), cy + dp(9.5f))
                    lineTo(cx + dp(3.5f), cy + dp(3.8f))
                    lineTo(cx + dp(0.5f), cy + dp(3.8f))
                    close()
                }
                canvas.drawPath(bolt, boltPaint)
            }
            WmoCodeMapper.isSnowCode(weatherCode) -> {
                drawCloudShape(canvas, cx, cy - radius * 0.22f, radius * 0.85f, cloudPaint)
                canvas.drawCircle(cx - dp(4f), cy + dp(5.5f), dp(1.5f), snowPaint)
                canvas.drawCircle(cx, cy + dp(7.5f), dp(1.5f), snowPaint)
                canvas.drawCircle(cx + dp(4f), cy + dp(5.5f), dp(1.5f), snowPaint)
            }
            WmoCodeMapper.isPrecipitationCode(weatherCode) || hasPrecip -> {
                drawCloudShape(canvas, cx, cy - radius * 0.22f, radius * 0.88f, cloudPaint)
                canvas.drawLine(cx - dp(4f), cy + dp(3.5f), cx - dp(5.2f), cy + dp(7.5f), rainPaint)
                canvas.drawLine(cx, cy + dp(4.5f), cx - dp(1.2f), cy + dp(8.5f), rainPaint)
                canvas.drawLine(cx + dp(4f), cy + dp(3.5f), cx + dp(2.8f), cy + dp(7.5f), rainPaint)
            }
            else -> {
                drawCloudShape(canvas, cx, cy + radius * 0.05f, radius * 0.92f, cloudPaint)
            }
        }
    }

    private fun drawCloudShape(canvas: Canvas, cx: Float, cy: Float, scale: Float, paint: Paint) {
        canvas.drawCircle(cx - scale * 0.34f, cy + scale * 0.06f, scale * 0.34f, paint)
        canvas.drawCircle(cx - scale * 0.02f, cy - scale * 0.14f, scale * 0.44f, paint)
        canvas.drawCircle(cx + scale * 0.36f, cy + scale * 0.08f, scale * 0.30f, paint)
        canvas.drawRect(
            cx - scale * 0.38f,
            cy + scale * 0.02f,
            cx + scale * 0.40f,
            cy + scale * 0.38f,
            paint
        )
    }
}
