package com.example.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.SearchHistoryEntity
import com.example.data.local.SettingsDataStore
import com.example.data.local.TegasDatabase
import com.example.data.remote.NetworkClient
import com.example.data.remote.SavedRoutesCloudRepository
import com.example.data.repository.MapRepository
import com.example.domain.model.AccountSessionState
import com.example.domain.model.AccountSyncGateway
import com.example.domain.model.AppSection
import com.example.domain.model.CustomPin
import com.example.domain.model.GeoMath
import com.example.domain.model.GeoPointData
import com.example.domain.model.LocalOnlySyncGateway
import com.example.domain.model.MapLayerType
import com.example.domain.model.NavigationLiveState
import com.example.domain.model.OfflineArea
import com.example.domain.model.PoiCategory
import com.example.domain.model.PoiPlace
import com.example.domain.model.RouteOption
import com.example.domain.model.RoutePreference
import com.example.domain.model.RouteWaypoint
import com.example.domain.model.SavedPlace
import com.example.domain.model.SavedPlaceType
import com.example.domain.model.SavedRoute
import com.example.domain.model.SearchCategoryFilter
import com.example.domain.model.SearchResult
import com.example.domain.model.SelectedLocationDetails
import com.example.domain.model.ToolMode
import com.example.domain.model.TravelMode
import com.example.domain.model.WeatherOverlayType
import com.example.services.GpsReading
import com.example.services.LocationTracker
import com.example.services.NavigationForegroundService
import com.example.services.NavigationServiceBridge
import com.example.services.OfflineTileManager
import com.example.services.RouteVoiceGuidanceEngine
import com.example.services.VoiceNavigator
import com.example.services.WeatherNotificationHelper
import com.example.ui.theme.ThemeMode
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.json.JSONArray
import java.util.Locale

@OptIn(FlowPreview::class)
class TegasMapViewModel(application: Application) : AndroidViewModel(application) {

    private val database = TegasDatabase.getInstance(application)
    private val settingsDataStore = SettingsDataStore(application)
    private val cloudSavedRoutes = SavedRoutesCloudRepository(application)
    private val repository = MapRepository(database, cloudSavedRoutes)
    private val locationTracker = LocationTracker(application)
    private val voiceNavigator = VoiceNavigator(application)
    private val voiceGuidanceEngine = RouteVoiceGuidanceEngine(voiceNavigator)
    private val notificationHelper = WeatherNotificationHelper(application)
    private val offlineTileManager = OfflineTileManager(application, NetworkClient.okHttpClient)
    private val syncGateway: AccountSyncGateway = LocalOnlySyncGateway()

    private val _uiState = MutableStateFlow(
        TegasMapUiState(
            hasLocationPermission = locationTracker.hasLocationPermission(),
            accountSession = syncGateway.getSessionState()
        )
    )
    val uiState: StateFlow<TegasMapUiState> = _uiState.asStateFlow()

    private val searchQueryFlow = MutableStateFlow("")
    private var gpsJob: Job? = null
    private var cloudRoutesJob: Job? = null
    private var syncedAuthUid: String? = null
    private var lastRecalcTimeMs = 0L
    private var initialWeatherLoaded = false
    private var lastUserWeatherPoint: GeoPointData? = null
    private var lastUserWeatherFetchMs: Long = 0L

    init {
        observeSettings()
        observeDatabaseFlows()
        observeNetwork()
        observeCompass()
        observeDebouncedSearch()
        refreshCacheSize()
        if (locationTracker.hasLocationPermission()) {
            startLocationTracking()
        } else {
            loadWeatherForPoint(_uiState.value.mapCenter, "London, UK")
        }
        refreshRainRadarFrame()
        observeBackgroundNavigatorBridge()
        onAuthUserChanged(cloudSavedRoutes.currentSignedInUid())
        seedInitialCommunityReports()
    }

    private fun seedInitialCommunityReports() {
        val now = System.currentTimeMillis()
        val seeds = listOf(
            com.example.domain.model.CommunityReport(
                id = "cr_seed_1",
                reporterName = "Tega Map Driver",
                incidentType = com.example.domain.model.CommunityIncidentType.TRAFFIC_JAM,
                note = "Slow traffic moving towards downtown junction",
                latitude = 51.5120,
                longitude = -0.1190,
                confirmCount = 4,
                timestampEpochMs = now - 15 * 60_000L
            ),
            com.example.domain.model.CommunityReport(
                id = "cr_seed_2",
                reporterName = "City Commuter",
                incidentType = com.example.domain.model.CommunityIncidentType.CONSTRUCTION,
                note = "Lane maintenance work with temporary cones",
                latitude = 51.5030,
                longitude = -0.1340,
                confirmCount = 2,
                timestampEpochMs = now - 35 * 60_000L
            )
        )
        _uiState.update { it.copy(communityReports = seeds) }
    }

    fun onAuthUserChanged(uid: String?, displayName: String? = null, email: String? = null) {
        if (uid == syncedAuthUid && uid != null) return
        syncedAuthUid = uid
        cloudRoutesJob?.cancel()
        cloudRoutesJob = null

        if (uid == null) {
            _uiState.update {
                it.copy(
                    accountSession = AccountSessionState(
                        isSignedIn = false,
                        displayName = null,
                        email = null,
                        lastSyncedEpochMs = it.accountSession.lastSyncedEpochMs,
                        syncStatusLabel = "Local Room storage (Sign in with Google to sync routes)"
                    )
                )
            }
            return
        }

        _uiState.update {
            it.copy(
                accountSession = it.accountSession.copy(
                    isSignedIn = true,
                    displayName = displayName ?: it.accountSession.displayName,
                    email = email ?: it.accountSession.email,
                    syncStatusLabel = "Syncing saved routes with Firestore…"
                )
            )
        }

        viewModelScope.launch {
            repository.syncSavedRoutesWithCloud(uid)
                .onSuccess {
                    _uiState.update {
                        it.copy(
                            accountSession = it.accountSession.copy(
                                isSignedIn = true,
                                lastSyncedEpochMs = System.currentTimeMillis(),
                                syncStatusLabel = "Synced with Google Cloud (Firestore)"
                            )
                        )
                    }
                }
                .onFailure {
                    _uiState.update {
                        it.copy(
                            accountSession = it.accountSession.copy(
                                isSignedIn = true,
                                syncStatusLabel = "Local Room active • Cloud sync will retry"
                            )
                        )
                    }
                }
        }

        cloudRoutesJob = viewModelScope.launch {
            cloudSavedRoutes.observeCloudSavedRoutes(uid).collectLatest { remoteRoutes ->
                repository.applyCloudSavedRoutesSnapshot(remoteRoutes)
                _uiState.update {
                    it.copy(
                        accountSession = it.accountSession.copy(
                            isSignedIn = true,
                            lastSyncedEpochMs = System.currentTimeMillis(),
                            syncStatusLabel = "Synced with Google Cloud (Firestore)"
                        )
                    )
                }
            }
        }
    }

    fun syncSavedRoutesNow() {
        val uid = cloudSavedRoutes.currentSignedInUid()
        if (uid == null) {
            showStatus("Sign in with Google in Connect to sync saved routes across devices.")
            return
        }
        viewModelScope.launch {
            repository.syncSavedRoutesWithCloud(uid)
                .onSuccess { count ->
                    _uiState.update {
                        it.copy(
                            accountSession = it.accountSession.copy(
                                isSignedIn = true,
                                lastSyncedEpochMs = System.currentTimeMillis(),
                                syncStatusLabel = "Synced with Google Cloud (Firestore)"
                            )
                        )
                    }
                    showStatus("Synced $count route(s) with Google Cloud.")
                }
                .onFailure { err ->
                    showStatus("Cloud sync failed: ${err.localizedMessage}")
                }
        }
    }

    private fun observeBackgroundNavigatorBridge() {
        viewModelScope.launch {
            NavigationServiceBridge.stopNavigationEvents.collect {
                stopLiveNavigation()
            }
        }
    }

    private fun observeSettings() {
        viewModelScope.launch {
            var initializedLayer = false
            settingsDataStore.settingsFlow.collectLatest { settings ->
                _uiState.update { state ->
                    state.copy(
                        settings = settings,
                        activeLayer = if (!initializedLayer) {
                            initializedLayer = true
                            settings.defaultMapLayer
                        } else state.activeLayer,
                        selectedTravelMode = if (!state.navigationState.isActive && state.routeOptions.isEmpty()) {
                            settings.defaultTravelMode
                        } else state.selectedTravelMode
                    )
                }
            }
        }
    }

    private fun observeDatabaseFlows() {
        viewModelScope.launch {
            repository.savedPlacesFlow.collectLatest { places ->
                _uiState.update { it.copy(savedPlaces = places) }
            }
        }
        viewModelScope.launch {
            repository.foldersFlow.collectLatest { folders ->
                _uiState.update { it.copy(folders = folders) }
            }
        }
        viewModelScope.launch {
            repository.savedRoutesFlow.collectLatest { routes ->
                _uiState.update { it.copy(savedRoutes = routes) }
            }
        }
        viewModelScope.launch {
            repository.searchHistoryFlow.collectLatest { history ->
                _uiState.update { it.copy(searchHistory = history) }
            }
        }
        viewModelScope.launch {
            repository.customPinsFlow.collectLatest { pins ->
                _uiState.update { it.copy(customPins = pins) }
            }
        }
        viewModelScope.launch {
            repository.offlineAreasFlow.collectLatest { areas ->
                _uiState.update { it.copy(offlineAreas = areas) }
            }
        }
    }

    private fun observeNetwork() {
        viewModelScope.launch {
            locationTracker.observeNetworkAvailability().collectLatest { online ->
                _uiState.update { it.copy(isOnline = online) }
            }
        }
    }

    private fun observeCompass() {
        viewModelScope.launch {
            locationTracker.observeCompassHeading().collectLatest { heading ->
                _uiState.update { it.copy(compassAzimuth = heading) }
            }
        }
    }

    private fun observeDebouncedSearch() {
        viewModelScope.launch {
            searchQueryFlow
                .debounce(450)
                .distinctUntilChanged()
                .collectLatest { query ->
                    if (query.trim().length >= 2) {
                        executeSearch(query)
                    } else if (query.isBlank()) {
                        _uiState.update { it.copy(searchResults = emptyList(), searchError = null, isSearching = false) }
                    }
                }
        }
    }

    fun onLocationPermissionUpdated(granted: Boolean) {
        _uiState.update { it.copy(hasLocationPermission = granted) }
        if (granted) {
            startLocationTracking(centerOnFirstFix = true)
        } else {
            showStatus("Location permission not granted. You can still search, pan, and plan routes manually.")
        }
    }

    private fun startLocationTracking(centerOnFirstFix: Boolean = false) {
        gpsJob?.cancel()
        var centered = !centerOnFirstFix
        gpsJob = viewModelScope.launch {
            locationTracker.observeLocationUpdates().collectLatest { reading ->
                _uiState.update { state ->
                    val shouldCenter = !centered || (state.navigationState.isActive && state.settings.autoFollowGps)
                    if (!centered) centered = true
                    state.copy(
                        gpsReading = reading,
                        mapCenter = if (shouldCenter) reading.point else state.mapCenter,
                        cameraRequest = if (!centered || (state.navigationState.isActive && state.navigationState.autoFollow)) {
                            MapCameraRequest(reading.point, if (state.navigationState.isActive) 17.5 else 15.0)
                        } else state.cameraRequest
                    )
                }
                val now = System.currentTimeMillis()
                val prevPt = lastUserWeatherPoint
                val movedSignificantly = prevPt != null && GeoMath.haversineMeters(prevPt, reading.point) > 2500.0
                if (!initialWeatherLoaded || (movedSignificantly && now - lastUserWeatherFetchMs > 60_000L)) {
                    initialWeatherLoaded = true
                    refreshUserLocationWeather(reading.point)
                }
                if (_uiState.value.navigationState.isActive) {
                    updateLiveNavigationProgress(reading)
                }
            }
        }
    }

    fun centerOnMyLocation() {
        if (!_uiState.value.hasLocationPermission && !locationTracker.hasLocationPermission()) {
            showStatus("Grant location permission to center on your GPS position.")
            return
        }
        val cachedGps = _uiState.value.gpsReading
        if (cachedGps != null) {
            _uiState.update {
                it.copy(
                    mapCenter = cachedGps.point,
                    cameraRequest = MapCameraRequest(cachedGps.point, 16.0),
                    navigationState = it.navigationState.copy(autoFollow = true)
                )
            }
        }
        viewModelScope.launch {
            val fresh = locationTracker.fetchCurrentPositionOnce()
            if (fresh != null) {
                _uiState.update {
                    it.copy(
                        gpsReading = fresh,
                        mapCenter = fresh.point,
                        cameraRequest = MapCameraRequest(fresh.point, 16.0),
                        navigationState = it.navigationState.copy(autoFollow = true)
                    )
                }
                if (_uiState.value.userLocationWeather == null) {
                    refreshUserLocationWeather(fresh.point)
                }
            } else if (cachedGps == null) {
                showStatus("Waiting for Fused Location GPS signal…")
            }
        }
    }

    fun navigateToSection(section: AppSection) {
        _uiState.update { it.copy(activeSection = section, isFullscreenMap = false) }
        if (section == AppSection.EXPLORE && _uiState.value.discoverPois.isEmpty()) {
            loadNearbyPois(_uiState.value.selectedPoiCategory)
        }
        if (section == AppSection.WEATHER && _uiState.value.weatherReport == null) {
            loadWeatherForPoint(_uiState.value.mapCenter, "Selected Location")
        }
    }

    fun toggleFullscreenMap() {
        _uiState.update { it.copy(isFullscreenMap = !it.isFullscreenMap) }
    }

    fun selectMapLayer(layer: MapLayerType) {
        // Switching layers never resets selected location or active route
        _uiState.update { it.copy(activeLayer = layer) }
    }

    fun selectWeatherOverlay(overlay: WeatherOverlayType) {
        _uiState.update { it.copy(weatherOverlay = overlay) }
        if ((overlay == WeatherOverlayType.RAIN_RADAR || overlay == WeatherOverlayType.PRECIP_CLOUD) &&
            _uiState.value.rainRadarFrame == null
        ) {
            refreshRainRadarFrame()
        }
        if (overlay != WeatherOverlayType.NONE) {
            val existing = _uiState.value.userLocationWeather
            val isStale = existing == null || (System.currentTimeMillis() - lastUserWeatherFetchMs) > 5 * 60_000L
            if (isStale) {
                refreshUserLocationWeather()
            }
        }
    }

    fun toggleMapWeatherLayer() {
        val current = _uiState.value.weatherOverlay
        val next = if (current == WeatherOverlayType.NONE) {
            WeatherOverlayType.OPEN_METEO_LIVE
        } else {
            WeatherOverlayType.NONE
        }
        selectWeatherOverlay(next)
        showStatus(
            if (next != WeatherOverlayType.NONE) "Open-Meteo weather layer enabled" else "Map weather layer hidden"
        )
    }

    fun refreshUserLocationWeather(explicitPoint: GeoPointData? = null) {
        val point = explicitPoint ?: _uiState.value.gpsReading?.point ?: _uiState.value.mapCenter
        val label = if (explicitPoint != null || _uiState.value.gpsReading != null) "Your Location" else "Map Center"
        lastUserWeatherPoint = point
        lastUserWeatherFetchMs = System.currentTimeMillis()
        loadWeatherForPoint(point, label, updateUserLocation = true)
    }

    private fun refreshRainRadarFrame() {
        viewModelScope.launch {
            val frame = repository.fetchLatestRainRadarFrame()
            if (frame != null) {
                _uiState.update { it.copy(rainRadarFrame = frame) }
            }
        }
    }

    fun onMapViewportMoved(center: GeoPointData, zoom: Double) {
        _uiState.update { it.copy(mapCenter = center, mapZoom = zoom) }
    }

    fun onMapUserGestureDisableAutoFollow() {
        if (_uiState.value.navigationState.isActive && _uiState.value.navigationState.autoFollow) {
            _uiState.update {
                it.copy(navigationState = it.navigationState.copy(autoFollow = false))
            }
        }
    }

    // --- Search ---
    fun onSearchQueryChanged(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
        searchQueryFlow.value = query
    }

    fun onSearchFilterSelected(filter: SearchCategoryFilter) {
        _uiState.update { it.copy(searchFilter = filter) }
        if (_uiState.value.searchQuery.trim().length >= 2) {
            executeSearch(_uiState.value.searchQuery)
        }
    }

    fun submitSearchNow() {
        val q = _uiState.value.searchQuery.trim()
        if (q.isNotEmpty()) executeSearch(q)
    }

    private fun executeSearch(query: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isSearching = true, searchError = null) }
            val result = repository.searchLocations(query, _uiState.value.searchFilter)
            result.onSuccess { list ->
                _uiState.update {
                    it.copy(
                        isSearching = false,
                        searchResults = list,
                        searchError = if (list.isEmpty()) "No matching locations found." else null
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isSearching = false,
                        searchError = err.localizedMessage ?: "Search request failed."
                    )
                }
            }
        }
    }

    fun selectSearchResult(result: SearchResult) {
        viewModelScope.launch {
            if (_uiState.value.settings.saveSearchHistory) {
                repository.recordSearchHistory(result)
            }
            _uiState.update {
                it.copy(
                    activeSection = AppSection.MAP,
                    searchResults = emptyList(),
                    searchQuery = result.title,
                    mapCenter = result.point,
                    cameraRequest = MapCameraRequest(result.point, 15.5),
                    selectedLocation = SelectedLocationDetails(
                        title = result.title,
                        subtitle = result.fullAddress,
                        point = result.point,
                        isLoadingDetails = true
                    )
                )
            }
            val elev = repository.fetchElevationMeters(result.point)
            _uiState.update { state ->
                state.copy(
                    selectedLocation = state.selectedLocation?.copy(
                        elevationMeters = elev,
                        isLoadingDetails = false
                    )
                )
            }
            loadWeatherForPoint(result.point, result.title)
        }
    }

    fun selectHistoryItem(item: SearchHistoryEntity) {
        val pt = GeoPointData(item.latitude, item.longitude)
        selectSearchResult(
            SearchResult(
                id = item.queryKey,
                title = item.displayName,
                subtitle = item.subtitle,
                fullAddress = item.subtitle,
                category = "history",
                point = pt
            )
        )
    }

    fun deleteSearchHistoryItem(key: String) {
        viewModelScope.launch { repository.deleteSearchHistoryItem(key) }
    }

    fun clearSearchHistory() {
        viewModelScope.launch {
            repository.clearSearchHistory()
            showStatus("Search history cleared.")
        }
    }

    // --- Map Tap & Tool Modes ---
    fun onMapSingleTap(point: GeoPointData) {
        when (_uiState.value.toolMode) {
            ToolMode.MEASURE_DISTANCE, ToolMode.MEASURE_AREA -> {
                _uiState.update { it.copy(measurePoints = it.measurePoints + point) }
            }
            ToolMode.PICK_COORDINATE -> {
                _uiState.update {
                    it.copy(
                        selectedLocation = SelectedLocationDetails(
                            title = "Picked Coordinate",
                            subtitle = GeoMath.formatDms(point.latitude, point.longitude),
                            point = point,
                            isLoadingDetails = true
                        )
                    )
                }
                lookupElevationForTool(point)
            }
            ToolMode.ADD_PIN -> {
                addCustomPin(
                    title = "Pin (${String.format(Locale.US, "%.4f, %.4f", point.latitude, point.longitude)})",
                    note = "Dropped on map",
                    point = point
                )
                _uiState.update { it.copy(toolMode = ToolMode.NONE) }
            }
            ToolMode.NONE -> {
                reverseGeocodePoint(point)
            }
        }
    }

    fun onMapLongPress(point: GeoPointData) {
        reverseGeocodePoint(point)
    }

    private fun reverseGeocodePoint(point: GeoPointData) {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    selectedLocation = SelectedLocationDetails(
                        title = "Pinned Location",
                        subtitle = String.format(Locale.US, "%.5f, %.5f", point.latitude, point.longitude),
                        point = point,
                        isLoadingDetails = true
                    )
                )
            }
            val rev = repository.reverseGeocode(point)
            val elev = repository.fetchElevationMeters(point)
            _uiState.update { state ->
                val resolved = rev.getOrNull()
                state.copy(
                    selectedLocation = SelectedLocationDetails(
                        title = resolved?.title ?: "Pinned Location",
                        subtitle = resolved?.fullAddress ?: String.format(Locale.US, "%.5f, %.5f", point.latitude, point.longitude),
                        point = point,
                        elevationMeters = elev,
                        isLoadingDetails = false
                    )
                )
            }
        }
    }

    fun dismissSelectedLocation() {
        _uiState.update { it.copy(selectedLocation = null) }
    }

    // --- Explore / Discover ---
    fun loadNearbyPois(category: PoiCategory) {
        val anchor = _uiState.value.gpsReading?.point ?: _uiState.value.mapCenter
        _uiState.update { it.copy(selectedPoiCategory = category, isLoadingPois = true, poiError = null) }
        viewModelScope.launch {
            repository.discoverNearbyPlaces(anchor, category)
                .onSuccess { list ->
                    _uiState.update {
                        it.copy(
                            isLoadingPois = false,
                            discoverPois = list,
                            poiError = if (list.isEmpty()) "No ${category.label.lowercase()} found within 3.5 km." else null
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isLoadingPois = false,
                            poiError = err.localizedMessage ?: "Overpass discovery failed."
                        )
                    }
                }
        }
    }

    fun toggleDiscoverViewMode(showMap: Boolean) {
        _uiState.update { it.copy(isDiscoverMapView = showMap) }
    }

    fun selectPoiOnMap(poi: PoiPlace) {
        _uiState.update {
            it.copy(
                activeSection = AppSection.MAP,
                mapCenter = poi.point,
                cameraRequest = MapCameraRequest(poi.point, 16.5),
                selectedLocation = SelectedLocationDetails(
                    title = poi.name,
                    subtitle = poi.address,
                    point = poi.point
                )
            )
        }
    }

    fun loadTransportAndRoadInfo() {
        val anchor = _uiState.value.gpsReading?.point ?: _uiState.value.mapCenter
        _uiState.update { it.copy(isLoadingTransport = true, transportError = null) }
        viewModelScope.launch {
            repository.fetchTransportAndRoadInfo(anchor)
                .onSuccess { list ->
                    _uiState.update {
                        it.copy(
                            isLoadingTransport = false,
                            transportFeatures = list,
                            transportError = if (list.isEmpty()) "No public transport stops or road restrictions tagged nearby." else null
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isLoadingTransport = false,
                            transportError = err.localizedMessage ?: "Transport query failed."
                        )
                    }
                }
        }
    }

    // --- Routing & Live Navigation ---
    fun startRouteToLocation(destination: RouteWaypoint) {
        val origin = _uiState.value.gpsReading?.let {
            RouteWaypoint("Current Location", it.point)
        } ?: RouteWaypoint("Map Center", _uiState.value.mapCenter)

        _uiState.update {
            it.copy(
                activeSection = AppSection.NAVIGATE,
                originWaypoint = origin,
                destinationWaypoint = destination
            )
        }
        calculateCurrentRoute()
    }

    fun setOriginWaypoint(waypoint: RouteWaypoint) {
        _uiState.update { it.copy(originWaypoint = waypoint) }
        if (_uiState.value.destinationWaypoint != null) calculateCurrentRoute()
    }

    fun setDestinationWaypoint(waypoint: RouteWaypoint) {
        _uiState.update { it.copy(destinationWaypoint = waypoint) }
        if (_uiState.value.originWaypoint != null) calculateCurrentRoute()
    }

    fun addIntermediateStop(waypoint: RouteWaypoint) {
        _uiState.update { it.copy(intermediateStops = it.intermediateStops + waypoint) }
        if (_uiState.value.originWaypoint != null && _uiState.value.destinationWaypoint != null) {
            calculateCurrentRoute()
        }
    }

    fun removeIntermediateStop(index: Int) {
        _uiState.update { state ->
            val updated = state.intermediateStops.toMutableList().apply {
                if (index in indices) removeAt(index)
            }
            state.copy(intermediateStops = updated)
        }
        if (_uiState.value.originWaypoint != null && _uiState.value.destinationWaypoint != null) {
            calculateCurrentRoute()
        }
    }

    fun swapOriginAndDestination() {
        val orig = _uiState.value.originWaypoint
        val dest = _uiState.value.destinationWaypoint
        _uiState.update {
            it.copy(
                originWaypoint = dest,
                destinationWaypoint = orig,
                intermediateStops = it.intermediateStops.reversed()
            )
        }
        if (orig != null && dest != null) calculateCurrentRoute()
    }

    fun selectTravelMode(mode: TravelMode) {
        _uiState.update { it.copy(selectedTravelMode = mode) }
        if (_uiState.value.originWaypoint != null && _uiState.value.destinationWaypoint != null) {
            calculateCurrentRoute()
        }
    }

    fun selectRoutePreference(preference: RoutePreference) {
        val currentOptions = _uiState.value.routeOptions
        if (currentOptions.isNotEmpty()) {
            val ranked = repository.rerankRoutesByPreference(currentOptions, preference)
            _uiState.update {
                it.copy(
                    selectedRoutePreference = preference,
                    routeOptions = ranked,
                    selectedRouteIndex = 0
                )
            }
            analyzeActiveRouteWeather()
        } else {
            _uiState.update { it.copy(selectedRoutePreference = preference) }
            if (_uiState.value.originWaypoint != null && _uiState.value.destinationWaypoint != null) {
                calculateCurrentRoute()
            }
        }
    }

    fun selectAlternativeRoute(index: Int) {
        _uiState.update { it.copy(selectedRouteIndex = index) }
        val active = _uiState.value.activeRoute
        if (active != null && _uiState.value.routeWeatherReport?.routeId != active.id) {
            analyzeActiveRouteWeather()
        }
    }

    fun clearRoute() {
        stopLiveNavigation()
        _uiState.update {
            it.copy(
                originWaypoint = null,
                destinationWaypoint = null,
                intermediateStops = emptyList(),
                routeOptions = emptyList(),
                selectedRouteIndex = 0,
                routeError = null,
                routeWeatherReport = null,
                activeRouteWeatherWarning = null,
                routeWeatherError = null
            )
        }
    }

    fun calculateCurrentRoute() {
        val orig = _uiState.value.originWaypoint ?: _uiState.value.gpsReading?.let {
            RouteWaypoint("Current Location", it.point)
        }
        val dest = _uiState.value.destinationWaypoint
        if (orig == null || dest == null) {
            _uiState.update { it.copy(routeError = "Select both starting point and destination.") }
            return
        }
        val allWaypoints = listOf(orig) + _uiState.value.intermediateStops + listOf(dest)
        _uiState.update {
            it.copy(
                originWaypoint = orig,
                isCalculatingRoute = true,
                routeError = null,
                routeWeatherReport = null,
                activeRouteWeatherWarning = null,
                routeWeatherError = null
            )
        }
        viewModelScope.launch {
            repository.calculateRoutes(
                waypoints = allWaypoints,
                mode = _uiState.value.selectedTravelMode,
                preference = _uiState.value.selectedRoutePreference
            )
                .onSuccess { routes ->
                    _uiState.update {
                        it.copy(
                            isCalculatingRoute = false,
                            routeOptions = routes,
                            selectedRouteIndex = 0,
                            routeError = null,
                            cameraRequest = routes.firstOrNull()?.geometry?.firstOrNull()?.let { pt ->
                                MapCameraRequest(pt, 13.5)
                            }
                        )
                    }
                    analyzeActiveRouteWeather()
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isCalculatingRoute = false,
                            routeError = err.localizedMessage ?: "Unable to calculate route."
                        )
                    }
                }
        }
    }

    fun analyzeActiveRouteWeather(departureOffsetHours: Int = 0) {
        val active = _uiState.value.activeRoute ?: return
        _uiState.update { it.copy(isAnalyzingRouteWeather = true, routeWeatherError = null) }
        viewModelScope.launch {
            repository.analyzeRouteWeather(active, departureOffsetHours)
                .onSuccess { report ->
                    _uiState.update {
                        it.copy(
                            isAnalyzingRouteWeather = false,
                            routeWeatherReport = report,
                            activeRouteWeatherWarning = if (report.hasWeatherWarning) report else null,
                            routeWeatherError = null
                        )
                    }
                    if (report.hasWeatherWarning &&
                        _uiState.value.settings.weatherNotificationsEnabled
                    ) {
                        notificationHelper.postWeatherNotification(
                            "Weather Warning",
                            report.summaryMessage
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isAnalyzingRouteWeather = false,
                            routeWeatherError = err.localizedMessage ?: "Unable to verify route weather."
                        )
                    }
                }
        }
    }

    fun dismissRouteWeatherWarning() {
        _uiState.update { it.copy(activeRouteWeatherWarning = null) }
    }

    fun startLiveNavigation() {
        val route = _uiState.value.activeRoute ?: return
        val firstStep = route.steps.firstOrNull()
        val destName = route.waypoints.lastOrNull()?.label ?: "Destination"
        val startAlert = voiceGuidanceEngine.announceRouteStart(
            route = route,
            voiceEnabled = _uiState.value.settings.voiceGuidanceEnabled
        )
        val initialNav = NavigationLiveState(
            isActive = true,
            autoFollow = true,
            isMinimized = false,
            currentStepIndex = 0,
            remainingDistanceMeters = route.distanceMeters,
            remainingDurationSeconds = route.durationSeconds,
            distanceToNextManeuverMeters = firstStep?.distanceMeters ?: route.distanceMeters,
            progressFraction = 0f,
            destinationLabel = destName,
            nextStreetName = firstStep?.streetName ?: destName,
            lastVoiceAlert = startAlert
        )
        _uiState.update {
            it.copy(
                activeSection = AppSection.MAP,
                navigationState = initialNav,
                cameraRequest = MapCameraRequest(
                    center = _uiState.value.gpsReading?.point ?: route.waypoints.first().point,
                    zoom = 17.5
                )
            )
        }
        syncBackgroundNavigatorNotification(route, initialNav)
    }

    fun stopLiveNavigation() {
        voiceGuidanceEngine.reset()
        voiceNavigator.stop()
        NavigationForegroundService.stop(getApplication())
        _uiState.update { it.copy(navigationState = NavigationLiveState()) }
    }

    private fun syncBackgroundNavigatorNotification(route: RouteOption, nav: NavigationLiveState) {
        val step = route.steps.getOrNull(nav.currentStepIndex)
        val imperial = _uiState.value.settings.useImperialUnits
        val nextDist = GeoMath.formatDistance(nav.distanceToNextManeuverMeters, imperial)
        val instruction = step?.let { "$nextDist • ${it.instruction}" }
            ?: "In $nextDist • Follow route"
        val remDist = GeoMath.formatDistance(nav.remainingDistanceMeters, imperial)
        val remTime = GeoMath.formatDuration(nav.remainingDurationSeconds)
        val eta = GeoMath.computeEta(nav.remainingDurationSeconds)
        val subText = "$remTime left ($remDist) • ETA $eta"
        val destLabel = route.waypoints.lastOrNull()?.label ?: "Destination"

        NavigationForegroundService.startOrUpdate(
            context = getApplication(),
            instruction = instruction,
            subText = subText,
            progressPercent = (nav.progressFraction * 100f).toInt(),
            destinationLabel = destLabel
        )
    }

    fun recenterNavigation() {
        val target = _uiState.value.gpsReading?.point
            ?: _uiState.value.activeRoute?.waypoints?.firstOrNull()?.point
            ?: _uiState.value.mapCenter
        _uiState.update {
            it.copy(
                navigationState = it.navigationState.copy(autoFollow = true),
                cameraRequest = MapCameraRequest(target, 17.5)
            )
        }
    }

    private fun updateLiveNavigationProgress(reading: GpsReading) {
        val route = _uiState.value.activeRoute ?: return
        val nav = _uiState.value.navigationState
        if (!nav.isActive || route.geometry.isEmpty()) return

        val settings = _uiState.value.settings
        val guidanceUpdate = voiceGuidanceEngine.evaluatePosition(
            currentPoint = reading.point,
            route = route,
            currentStepIndex = nav.currentStepIndex,
            useImperialUnits = settings.useImperialUnits,
            voiceEnabled = settings.voiceGuidanceEnabled
        )

        val now = System.currentTimeMillis()
        if (guidanceUpdate.isOffRoute && !nav.isRecalculating && (now - lastRecalcTimeMs) > 12_000L) {
            lastRecalcTimeMs = now
            recalculateRouteFromCurrentGps(reading.point)
            return
        }

        val steps = route.steps
        val stepIdx = guidanceUpdate.currentStepIndex
        val destPoint = route.waypoints.last().point
        val remainingDist = GeoMath.haversineMeters(reading.point, destPoint)
        val totalDist = route.distanceMeters.coerceAtLeast(1.0)
        val progress = (1.0 - (remainingDist / totalDist)).toFloat().coerceIn(0f, 1f)
        val avgSpeed = (route.distanceMeters / route.durationSeconds.coerceAtLeast(1.0)).coerceAtLeast(1.0)
        val remainingSecs = remainingDist / avgSpeed

        val destName = route.waypoints.lastOrNull()?.label ?: "Destination"
        val nextStreet = steps.getOrNull(stepIdx)?.streetName ?: destName

        val updatedNav = nav.copy(
            currentStepIndex = stepIdx,
            remainingDistanceMeters = remainingDist,
            remainingDurationSeconds = remainingSecs,
            distanceToNextManeuverMeters = guidanceUpdate.distanceToNextTurnMeters,
            currentSpeedMps = reading.speedMps,
            headingDegrees = if (reading.bearingDegrees != 0f) reading.bearingDegrees else _uiState.value.compassAzimuth,
            isOffRoute = guidanceUpdate.isOffRoute,
            progressFraction = progress,
            destinationLabel = destName,
            nextStreetName = nextStreet,
            lastVoiceAlert = guidanceUpdate.vocalAlert ?: nav.lastVoiceAlert
        )

        _uiState.update {
            it.copy(navigationState = updatedNav)
        }
        syncBackgroundNavigatorNotification(route, updatedNav)
    }

    private fun recalculateRouteFromCurrentGps(currentPoint: GeoPointData) {
        val dest = _uiState.value.destinationWaypoint ?: return
        val recalcAlert = voiceGuidanceEngine.announceOffRoute(
            voiceEnabled = _uiState.value.settings.voiceGuidanceEnabled
        )
        _uiState.update {
            it.copy(
                navigationState = it.navigationState.copy(
                    isRecalculating = true,
                    lastVoiceAlert = recalcAlert ?: it.navigationState.lastVoiceAlert
                )
            )
        }
        viewModelScope.launch {
            val waypoints = listOf(RouteWaypoint("Current Location", currentPoint)) +
                _uiState.value.intermediateStops + listOf(dest)
            repository.calculateRoutes(
                waypoints = waypoints,
                mode = _uiState.value.selectedTravelMode,
                preference = _uiState.value.selectedRoutePreference
            )
                .onSuccess { routes ->
                    voiceGuidanceEngine.reset()
                    _uiState.update {
                        it.copy(
                            routeOptions = routes,
                            selectedRouteIndex = 0,
                            navigationState = it.navigationState.copy(
                                isRecalculating = false,
                                isOffRoute = false,
                                currentStepIndex = 0
                            )
                        )
                    }
                    analyzeActiveRouteWeather()
                }
                .onFailure {
                    _uiState.update {
                        it.copy(navigationState = it.navigationState.copy(isRecalculating = false))
                    }
                }
        }
    }

    // --- Weather ---
    fun loadWeatherForPoint(
        point: GeoPointData,
        label: String,
        updateUserLocation: Boolean = false
    ) {
        _uiState.update { it.copy(isLoadingWeather = true, weatherError = null) }
        viewModelScope.launch {
            repository.fetchWeather(point, label)
                .onSuccess { report ->
                    _uiState.update {
                        val shouldUpdateUserLoc = updateUserLocation ||
                            it.userLocationWeather == null ||
                            label == "Current Location" ||
                            label == "Your Location"
                        if (shouldUpdateUserLoc) {
                            lastUserWeatherPoint = point
                            lastUserWeatherFetchMs = System.currentTimeMillis()
                        }
                        it.copy(
                            isLoadingWeather = false,
                            weatherReport = report,
                            userLocationWeather = if (shouldUpdateUserLoc) report else it.userLocationWeather,
                            weatherError = null
                        )
                    }
                    if (_uiState.value.settings.weatherNotificationsEnabled && _uiState.value.settings.rainAlertsEnabled) {
                        report.advisories.firstOrNull()?.let { alert ->
                            notificationHelper.postWeatherNotification(
                                "${report.locationLabel}: ${alert.title}",
                                alert.description
                            )
                        }
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isLoadingWeather = false,
                            weatherError = err.localizedMessage ?: "Failed to load weather data."
                        )
                    }
                }
        }
    }

    // --- Saved Places & Routes & GeoJSON ---
    fun savePlace(
        name: String,
        address: String,
        point: GeoPointData,
        folderName: String = "General",
        notes: String = "",
        type: SavedPlaceType = SavedPlaceType.FAVOURITE
    ) {
        viewModelScope.launch {
            val elev = repository.fetchElevationMeters(point)
            repository.savePlace(
                SavedPlace(
                    name = name.ifBlank { "Saved Place" },
                    address = address,
                    notes = notes,
                    folderName = folderName,
                    type = type,
                    latitude = point.latitude,
                    longitude = point.longitude,
                    elevationMeters = elev
                )
            )
            showStatus("Saved \"$name\" to $folderName")
        }
    }

    fun updateSavedPlace(place: SavedPlace) {
        viewModelScope.launch {
            repository.savePlace(place)
            showStatus("Updated \"${place.name}\"")
        }
    }

    fun deleteSavedPlace(id: Long) {
        viewModelScope.launch { repository.deleteSavedPlace(id) }
    }

    fun createFolder(name: String) {
        viewModelScope.launch { repository.createFolder(name) }
    }

    fun saveCurrentRoute(name: String, pinnedQuickAccess: Boolean = false) {
        val route = _uiState.value.activeRoute ?: return
        viewModelScope.launch {
            repository.saveRoute(route, name, pinnedQuickAccess)
            val suffix = if (cloudSavedRoutes.currentSignedInUid() != null) " & synced to Cloud" else ""
            showStatus("Route saved to Room$suffix.")
        }
    }

    fun renameSavedRoute(routeId: Long, newName: String) {
        viewModelScope.launch {
            repository.renameSavedRoute(routeId, newName)
            showStatus("Renamed route.")
        }
    }

    fun togglePinSavedRoute(routeId: Long) {
        viewModelScope.launch {
            repository.togglePinSavedRoute(routeId)
        }
    }

    fun loadSavedRoute(saved: SavedRoute) {
        viewModelScope.launch {
            repository.recordSavedRouteUsed(saved.id)
        }
        val geom = mutableListOf<GeoPointData>()
        runCatching {
            val arr = JSONArray(saved.geometryJson)
            for (i in 0 until arr.length()) {
                val pair = arr.getJSONArray(i)
                geom.add(GeoPointData(pair.getDouble(0), pair.getDouble(1)))
            }
        }
        val origin = RouteWaypoint(saved.originLabel, GeoPointData(saved.originLat, saved.originLng))
        val dest = RouteWaypoint(saved.destinationLabel, GeoPointData(saved.destLat, saved.destLng))
        val restored = RouteOption(
            id = "saved_${saved.id}",
            summary = saved.name,
            mode = saved.travelMode,
            distanceMeters = saved.distanceMeters,
            durationSeconds = saved.durationSeconds,
            geometry = geom,
            steps = emptyList(),
            waypoints = listOf(origin, dest)
        )
        _uiState.update {
            it.copy(
                activeSection = AppSection.NAVIGATE,
                originWaypoint = origin,
                destinationWaypoint = dest,
                selectedTravelMode = saved.travelMode,
                routeOptions = listOf(restored),
                selectedRouteIndex = 0
            )
        }
        // Refresh full turn-by-turn steps from OSRM when online
        if (_uiState.value.isOnline) {
            calculateCurrentRoute()
        }
    }

    fun deleteSavedRoute(id: Long) {
        viewModelScope.launch { repository.deleteSavedRoute(id) }
    }

    fun buildGeoJsonExportString(): String {
        return repository.exportSavedPlacesToGeoJson(
            _uiState.value.savedPlaces,
            _uiState.value.customPins
        )
    }

    fun importGeoJson(rawJson: String) {
        viewModelScope.launch {
            repository.importGeoJson(rawJson)
                .onSuccess { count -> showStatus("Imported $count location(s) from GeoJSON.") }
                .onFailure { err -> showStatus("Import failed: ${err.localizedMessage}") }
        }
    }

    // --- Map Tools & Pins ---
    fun setToolMode(mode: ToolMode) {
        _uiState.update { it.copy(toolMode = mode) }
    }

    fun clearMeasurePoints() {
        _uiState.update { it.copy(measurePoints = emptyList()) }
    }

    fun undoLastMeasurePoint() {
        _uiState.update { state ->
            state.copy(measurePoints = state.measurePoints.dropLast(1))
        }
    }

    fun lookupElevationForTool(point: GeoPointData) {
        viewModelScope.launch {
            val elev = repository.fetchElevationMeters(point)
            _uiState.update { state ->
                state.copy(
                    toolElevationMeters = elev,
                    selectedLocation = state.selectedLocation?.copy(
                        elevationMeters = elev,
                        isLoadingDetails = false
                    )
                )
            }
        }
    }

    fun jumpToCoordinates(lat: Double, lon: Double) {
        val pt = GeoPointData(lat.coerceIn(-85.0, 85.0), lon.coerceIn(-180.0, 180.0))
        _uiState.update {
            it.copy(
                activeSection = AppSection.MAP,
                mapCenter = pt,
                cameraRequest = MapCameraRequest(pt, 15.0)
            )
        }
        reverseGeocodePoint(pt)
    }

    fun centerMapOn(point: GeoPointData, zoom: Double = 15.0) {
        val pt = GeoPointData(point.latitude.coerceIn(-85.0, 85.0), point.longitude.coerceIn(-180.0, 180.0))
        _uiState.update {
            it.copy(
                mapCenter = pt,
                cameraRequest = MapCameraRequest(pt, zoom)
            )
        }
    }

    fun selectCoordinatesDirectly(point: GeoPointData, label: String) {
        val pt = GeoPointData(point.latitude.coerceIn(-85.0, 85.0), point.longitude.coerceIn(-180.0, 180.0))
        _uiState.update {
            it.copy(
                activeSection = AppSection.MAP,
                mapCenter = pt,
                cameraRequest = MapCameraRequest(pt, 16.0),
                selectedLocation = SelectedLocationDetails(
                    title = label.ifBlank { "Shared Location" },
                    subtitle = String.format(Locale.US, "%.5f, %.5f", pt.latitude, pt.longitude),
                    point = pt
                )
            )
        }
    }

    fun addCustomPin(title: String, note: String, point: GeoPointData, colorHex: String = "#007B83") {
        viewModelScope.launch {
            repository.upsertCustomPin(
                CustomPin(
                    title = title.ifBlank { "Custom Pin" },
                    note = note,
                    latitude = point.latitude,
                    longitude = point.longitude,
                    colorHex = colorHex
                )
            )
            showStatus("Added pin \"$title\"")
        }
    }

    fun updateCustomPin(pin: CustomPin) {
        viewModelScope.launch { repository.upsertCustomPin(pin) }
    }

    fun moveCustomPin(pinId: Long, newPoint: GeoPointData) {
        val existing = _uiState.value.customPins.find { it.id == pinId } ?: return
        viewModelScope.launch {
            repository.upsertCustomPin(
                existing.copy(latitude = newPoint.latitude, longitude = newPoint.longitude)
            )
        }
    }

    fun deleteCustomPin(id: Long) {
        viewModelScope.launch { repository.deleteCustomPin(id) }
    }

    // --- Offline Map Areas ---
    fun downloadCurrentMapArea(areaName: String, layer: MapLayerType) {
        val center = _uiState.value.mapCenter
        val deltaLat = 0.035
        val deltaLon = 0.045
        val north = (center.latitude + deltaLat).coerceAtMost(85.0)
        val south = (center.latitude - deltaLat).coerceAtLeast(-85.0)
        val east = (center.longitude + deltaLon).coerceAtMost(180.0)
        val west = (center.longitude - deltaLon).coerceAtLeast(-180.0)
        val minZoom = 12
        val maxZoom = 15

        viewModelScope.launch {
            _uiState.update {
                it.copy(offlineDownloadProgress = OfflineDownloadProgress(true, 0, 1, areaName))
            }
            val result = offlineTileManager.downloadBoundedArea(
                layer = layer,
                north = north,
                south = south,
                east = east,
                west = west,
                minZoom = minZoom,
                maxZoom = maxZoom
            ) { done, total ->
                _uiState.update {
                    it.copy(offlineDownloadProgress = OfflineDownloadProgress(true, done, total, areaName))
                }
            }
            result.onSuccess { outcome ->
                repository.insertOfflineArea(
                    OfflineArea(
                        name = areaName.ifBlank { "Offline Area" },
                        layerType = layer,
                        north = north,
                        south = south,
                        east = east,
                        west = west,
                        minZoom = minZoom,
                        maxZoom = maxZoom,
                        tileCount = outcome.downloadedTiles,
                        sizeBytes = outcome.totalBytes
                    )
                )
                refreshCacheSize()
                showStatus("Downloaded ${outcome.downloadedTiles} tiles for \"$areaName\".")
            }.onFailure { err ->
                showStatus(err.localizedMessage ?: "Offline download failed.")
            }
            _uiState.update { it.copy(offlineDownloadProgress = OfflineDownloadProgress()) }
        }
    }

    fun deleteOfflineArea(id: Long) {
        viewModelScope.launch { repository.deleteOfflineArea(id) }
    }

    fun clearOfflineTileCache() {
        viewModelScope.launch {
            offlineTileManager.clearTileCache()
            refreshCacheSize()
            showStatus("Map tile cache cleared.")
        }
    }

    fun refreshCacheSize() {
        _uiState.update { it.copy(tileCacheBytes = offlineTileManager.getCacheSizeBytes()) }
    }

    // --- Settings ---
    fun setThemeMode(mode: ThemeMode) = viewModelScope.launch { settingsDataStore.setThemeMode(mode) }
    fun setDefaultMapLayer(layer: MapLayerType) = viewModelScope.launch { settingsDataStore.setDefaultMapLayer(layer) }
    fun setDefaultTravelMode(mode: TravelMode) = viewModelScope.launch { settingsDataStore.setDefaultTravelMode(mode) }
    fun setVoiceGuidance(enabled: Boolean) = viewModelScope.launch { settingsDataStore.setVoiceGuidance(enabled) }
    fun setImperialUnits(enabled: Boolean) = viewModelScope.launch { settingsDataStore.setImperialUnits(enabled) }
    fun setFahrenheit(enabled: Boolean) = viewModelScope.launch { settingsDataStore.setFahrenheit(enabled) }
    fun setMapRotation(enabled: Boolean) = viewModelScope.launch { settingsDataStore.setMapRotation(enabled) }
    fun setAutoFollowGps(enabled: Boolean) = viewModelScope.launch { settingsDataStore.setAutoFollowGps(enabled) }
    fun setShowCompass(enabled: Boolean) = viewModelScope.launch { settingsDataStore.setShowCompass(enabled) }
    fun setShowScaleBar(enabled: Boolean) = viewModelScope.launch { settingsDataStore.setShowScaleBar(enabled) }
    fun setWeatherNotifications(enabled: Boolean) = viewModelScope.launch { settingsDataStore.setWeatherNotifications(enabled) }
    fun setRainAlerts(enabled: Boolean) = viewModelScope.launch { settingsDataStore.setRainAlerts(enabled) }
    fun setSaveSearchHistory(enabled: Boolean) = viewModelScope.launch { settingsDataStore.setSaveSearchHistory(enabled) }
    fun setSaveLocationHistory(enabled: Boolean) = viewModelScope.launch { settingsDataStore.setSaveLocationHistory(enabled) }

    fun clearAllStoredData() {
        viewModelScope.launch {
            repository.clearAllUserData()
            offlineTileManager.clearTileCache()
            refreshCacheSize()
            showStatus("All saved places, routes, history, and caches cleared.")
        }
    }

    // --- Navigation Minimize & Persistent Bar ---
    fun setMinimizeNavigation(minimized: Boolean) {
        _uiState.update { it.copy(navigationState = it.navigationState.copy(isMinimized = minimized)) }
    }

    fun toggleMinimizeNavigation() {
        _uiState.update { it.copy(navigationState = it.navigationState.copy(isMinimized = !it.navigationState.isMinimized)) }
    }

    // --- Community Road Incidents & Reporting ---
    fun submitCommunityReport(
        type: com.example.domain.model.CommunityIncidentType,
        note: String,
        point: GeoPointData
    ) {
        val newReport = com.example.domain.model.CommunityReport(
            id = "cr_${System.currentTimeMillis()}",
            reporterName = _uiState.value.accountSession.displayName ?: "Local Community Driver",
            incidentType = type,
            note = note.ifBlank { type.description },
            latitude = point.latitude,
            longitude = point.longitude,
            confirmCount = 1,
            timestampEpochMs = System.currentTimeMillis()
        )
        _uiState.update { state ->
            val filtered = state.communityReports.filter { !it.isExpired() }
            state.copy(
                communityReports = listOf(newReport) + filtered,
                selectedCommunityReport = newReport
            )
        }
        showStatus("Incident submitted: ${type.label} added to live map.")
    }

    fun confirmCommunityReport(reportId: String) {
        _uiState.update { state ->
            val updated = state.communityReports.map { rep ->
                if (rep.id == reportId) rep.copy(confirmCount = rep.confirmCount + 1) else rep
            }
            state.copy(
                communityReports = updated,
                selectedCommunityReport = updated.firstOrNull { it.id == reportId } ?: state.selectedCommunityReport
            )
        }
        showStatus("Thank you for confirming this road condition!")
    }

    fun selectCommunityReport(report: com.example.domain.model.CommunityReport?) {
        _uiState.update { it.copy(selectedCommunityReport = report) }
    }

    fun dismissCommunityReport() {
        _uiState.update { it.copy(selectedCommunityReport = null) }
    }

    fun showStatus(message: String) {
        _uiState.update { it.copy(statusMessage = message) }
    }

    fun clearStatusMessage() {
        _uiState.update { it.copy(statusMessage = null) }
    }

    override fun onCleared() {
        super.onCleared()
        voiceNavigator.shutdown()
        NavigationForegroundService.stop(getApplication())
    }
}
