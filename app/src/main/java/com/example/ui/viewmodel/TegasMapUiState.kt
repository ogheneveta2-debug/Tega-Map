package com.example.ui.viewmodel

import com.example.data.local.AppSettings
import com.example.data.local.SearchHistoryEntity
import com.example.domain.model.AccountSessionState
import com.example.domain.model.AppSection
import com.example.domain.model.CustomPin
import com.example.domain.model.GeoMath
import com.example.domain.model.GeoPointData
import com.example.domain.model.MapLayerType
import com.example.domain.model.NavigationLiveState
import com.example.domain.model.OfflineArea
import com.example.domain.model.PoiCategory
import com.example.domain.model.PoiPlace
import com.example.domain.model.RouteOption
import com.example.domain.model.RoutePreference
import com.example.domain.model.RouteWaypoint
import com.example.domain.model.RouteWeatherReport
import com.example.domain.model.SavedPlace
import com.example.domain.model.SavedPlaceType
import com.example.domain.model.SavedRoute
import com.example.domain.model.SearchCategoryFilter
import com.example.domain.model.SearchResult
import com.example.domain.model.SelectedLocationDetails
import com.example.domain.model.ToolMode
import com.example.domain.model.TransportFeature
import com.example.domain.model.TravelMode
import com.example.domain.model.WeatherOverlayType
import com.example.domain.model.WeatherReport
import com.example.services.GpsReading

data class MapCameraRequest(
    val center: GeoPointData,
    val zoom: Double = 15.0,
    val requestId: Long = System.currentTimeMillis()
)

data class OfflineDownloadProgress(
    val isDownloading: Boolean = false,
    val doneTiles: Int = 0,
    val totalTiles: Int = 0,
    val areaName: String = ""
)

data class TegasMapUiState(
    val activeSection: AppSection = AppSection.MAP,
    val isFullscreenMap: Boolean = false,
    val isOnline: Boolean = true,
    val hasLocationPermission: Boolean = false,
    val gpsReading: GpsReading? = null,
    val compassAzimuth: Float = 0f,
    val mapCenter: GeoPointData = GeoPointData(51.5074, -0.1278),
    val mapZoom: Double = 13.5,
    val cameraRequest: MapCameraRequest? = null,
    val activeLayer: MapLayerType = MapLayerType.STANDARD,
    val weatherOverlay: WeatherOverlayType = WeatherOverlayType.OPEN_METEO_LIVE,
    val rainRadarFrame: Pair<String, String>? = null,

    // Search
    val searchQuery: String = "",
    val searchFilter: SearchCategoryFilter = SearchCategoryFilter.ALL,
    val isSearching: Boolean = false,
    val searchResults: List<SearchResult> = emptyList(),
    val searchError: String? = null,
    val searchHistory: List<SearchHistoryEntity> = emptyList(),
    val selectedLocation: SelectedLocationDetails? = null,

    // Explore / Discover & Transport
    val selectedPoiCategory: PoiCategory = PoiCategory.RESTAURANT,
    val discoverPois: List<PoiPlace> = emptyList(),
    val isLoadingPois: Boolean = false,
    val poiError: String? = null,
    val isDiscoverMapView: Boolean = false,
    val transportFeatures: List<TransportFeature> = emptyList(),
    val isLoadingTransport: Boolean = false,
    val transportError: String? = null,

    // Route Planner & Navigation
    val originWaypoint: RouteWaypoint? = null,
    val destinationWaypoint: RouteWaypoint? = null,
    val intermediateStops: List<RouteWaypoint> = emptyList(),
    val selectedTravelMode: TravelMode = TravelMode.DRIVING,
    val selectedRoutePreference: RoutePreference = RoutePreference.FASTEST,
    val routeOptions: List<RouteOption> = emptyList(),
    val selectedRouteIndex: Int = 0,
    val isCalculatingRoute: Boolean = false,
    val routeError: String? = null,
    val routeWeatherReport: RouteWeatherReport? = null,
    val activeRouteWeatherWarning: RouteWeatherReport? = null,
    val isAnalyzingRouteWeather: Boolean = false,
    val routeWeatherError: String? = null,
    val navigationState: NavigationLiveState = NavigationLiveState(),

    // Weather
    val weatherReport: WeatherReport? = null,
    val userLocationWeather: WeatherReport? = null,
    val isLoadingWeather: Boolean = false,
    val weatherError: String? = null,

    // Saved & Tools
    val savedPlaces: List<SavedPlace> = emptyList(),
    val folders: List<String> = listOf("General", "Travel", "Work & Commute"),
    val savedRoutes: List<SavedRoute> = emptyList(),
    val customPins: List<CustomPin> = emptyList(),
    val toolMode: ToolMode = ToolMode.NONE,
    val measurePoints: List<GeoPointData> = emptyList(),
    val toolElevationMeters: Double? = null,

    // Community Incident & Road Reports
    val communityReports: List<com.example.domain.model.CommunityReport> = emptyList(),
    val selectedCommunityReport: com.example.domain.model.CommunityReport? = null,

    // Offline & Settings & Account
    val offlineAreas: List<OfflineArea> = emptyList(),
    val tileCacheBytes: Long = 0L,
    val offlineDownloadProgress: OfflineDownloadProgress = OfflineDownloadProgress(),
    val settings: AppSettings = AppSettings(),
    val accountSession: AccountSessionState = AccountSessionState(),
    val statusMessage: String? = null
) {
    val activeRoute: RouteOption?
        get() = routeOptions.getOrNull(selectedRouteIndex)

    val measuredDistanceMeters: Double
        get() = GeoMath.polylineDistanceMeters(measurePoints)

    val measuredAreaSqMeters: Double
        get() = GeoMath.sphericalPolygonAreaSqMeters(measurePoints)
}
