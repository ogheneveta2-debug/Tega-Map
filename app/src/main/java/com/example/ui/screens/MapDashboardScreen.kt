package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AddLocationAlt
import androidx.compose.material.icons.rounded.CenterFocusStrong
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Directions
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.ShareLocation
import androidx.compose.material.icons.rounded.Straighten
import androidx.compose.material.icons.rounded.TurnRight
import androidx.compose.material.icons.rounded.Undo
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.domain.model.AppSection
import com.example.domain.model.CallType
import com.example.domain.model.GeoMath
import com.example.domain.model.GeoPointData
import com.example.domain.model.LiveLocationShare
import com.example.domain.model.RouteWaypoint
import com.example.domain.model.SavedPlaceType
import com.example.domain.model.ToolMode
import com.example.domain.model.WeatherOverlayType
import com.example.ui.components.CommunityReportBottomCard
import com.example.ui.components.FloatingSearchBarAndShortcuts
import com.example.ui.components.FriendLiveLocationBottomCard
import com.example.ui.components.MapFloatingControlsColumn
import com.example.ui.components.MapLayerSelectorSheet
import com.example.ui.components.MapWeatherOverlayBottomCard
import com.example.ui.components.NavigationManeuverUtils
import com.example.ui.components.OfflineStatusBanner
import com.example.ui.components.OsmMapView
import com.example.ui.components.PersistentMiniNavigatorBar
import com.example.ui.components.ReportIncidentDialog
import com.example.ui.components.SelectedLocationBottomCard
import com.example.ui.viewmodel.ConnectViewModel
import com.example.ui.viewmodel.TegasMapUiState
import com.example.ui.viewmodel.TegasMapViewModel
import java.util.Locale

@Composable
fun MapDashboardScreen(
    state: TegasMapUiState,
    viewModel: TegasMapViewModel,
    connectViewModel: ConnectViewModel? = null,
    onRequestLocationPermission: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var searchFocused by remember { mutableStateOf(false) }
    var showLayersSheet by remember { mutableStateOf(false) }
    var showSaveDialog by remember { mutableStateOf(false) }
    var showReportIncidentDialog by remember { mutableStateOf(false) }
    var showWeatherOverlayCard by remember { mutableStateOf(false) }

    val friendsLiveLocations = connectViewModel?.friendsLiveLocations?.collectAsStateWithLifecycle()?.value.orEmpty()
    val friendsMapFocus = connectViewModel?.friendsMapFocus?.collectAsStateWithLifecycle()?.value == true
    val selectedFriendLive = connectViewModel?.selectedFriendLive?.collectAsStateWithLifecycle()?.value
    val myLocationShare = connectViewModel?.myLocationShare?.collectAsStateWithLifecycle()?.value

    var pendingFriendCall by remember { mutableStateOf<Pair<LiveLocationShare, CallType>?>(null) }
    val friendCallPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val hasAudio = grants[Manifest.permission.RECORD_AUDIO] == true ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        val hasCam = grants[Manifest.permission.CAMERA] == true ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        val req = pendingFriendCall
        pendingFriendCall = null
        if (req != null && hasAudio && connectViewModel != null) {
            connectViewModel.startCall(
                req.first.ownerUid,
                req.first.ownerName,
                req.first.ownerPhotoUrl,
                req.second,
                hasCam,
                true
            )
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        // Central Interactive Map
        OsmMapView(
            modifier = Modifier.fillMaxSize(),
            initialCenter = state.mapCenter,
            initialZoom = state.mapZoom,
            cameraRequest = state.cameraRequest,
            activeLayer = state.activeLayer,
            weatherOverlay = state.weatherOverlay,
            rainRadarFrame = state.rainRadarFrame,
            mapRotationEnabled = state.settings.mapRotationEnabled,
            showScaleBar = state.settings.showScaleBar,
            gpsReading = state.gpsReading,
            selectedLocation = state.selectedLocation,
            pois = if (friendsMapFocus) emptyList() else state.discoverPois,
            savedPlaces = if (friendsMapFocus) emptyList() else state.savedPlaces,
            customPins = if (friendsMapFocus) emptyList() else state.customPins,
            routeOptions = state.routeOptions,
            selectedRouteIndex = state.selectedRouteIndex,
            toolMode = state.toolMode,
            measurePoints = state.measurePoints,
            friendLiveLocations = friendsLiveLocations,
            communityReports = state.communityReports,
            routeWeatherCheckpoints = state.routeWeatherReport?.hazards.orEmpty(),
            userLocationWeather = state.userLocationWeather,
            useFahrenheit = state.settings.useFahrenheit,
            onSingleTap = { pt ->
                searchFocused = false
                showWeatherOverlayCard = false
                connectViewModel?.selectFriendLiveMarker(null)
                viewModel.onMapSingleTap(pt)
            },
            onLongPress = { pt ->
                searchFocused = false
                showWeatherOverlayCard = false
                connectViewModel?.selectFriendLiveMarker(null)
                viewModel.onMapLongPress(pt)
            },
            onViewportChanged = { center, zoom ->
                viewModel.onMapViewportMoved(center, zoom)
            },
            onUserTouchGesture = {
                viewModel.onMapUserGestureDisableAutoFollow()
            },
            onPoiClick = { poi ->
                showWeatherOverlayCard = false
                connectViewModel?.selectFriendLiveMarker(null)
                viewModel.selectPoiOnMap(poi)
            },
            onCommunityReportClick = { report ->
                showWeatherOverlayCard = false
                viewModel.selectCommunityReport(report)
            },
            onCustomPinMoved = { id, pt -> viewModel.moveCustomPin(id, pt) },
            onFriendLocationClick = { share ->
                showWeatherOverlayCard = false
                viewModel.dismissSelectedLocation()
                connectViewModel?.selectFriendLiveMarker(share)
            },
            onWeatherMarkerClick = {
                viewModel.dismissSelectedLocation()
                viewModel.dismissCommunityReport()
                connectViewModel?.selectFriendLiveMarker(null)
                showWeatherOverlayCard = true
            }
        )

        // Live Turn-by-Turn Navigation HUD (takes priority over search bar when active)
        if (state.navigationState.isActive && state.activeRoute != null) {
            if (state.navigationState.isMinimized) {
                PersistentMiniNavigatorBar(
                    state = state,
                    onOpenMap = { viewModel.setMinimizeNavigation(false) },
                    onExitNavigation = { viewModel.stopLiveNavigation() },
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .windowInsetsPadding(WindowInsets.safeDrawing)
                        .padding(horizontal = 14.dp, vertical = 12.dp)
                )
            } else {
                LiveNavigationOverlay(
                    state = state,
                    onRecenter = { viewModel.recenterNavigation() },
                    onMinimize = { viewModel.setMinimizeNavigation(true) },
                    onToggleVoice = {
                        viewModel.setVoiceGuidance(!state.settings.voiceGuidanceEnabled)
                    },
                    onExitNavigation = { viewModel.stopLiveNavigation() },
                    modifier = Modifier
                        .fillMaxSize()
                        .windowInsetsPadding(WindowInsets.safeDrawing)
                        .padding(14.dp)
                )
            }
        } else {
            // Top Floating Search Bar + Shortcuts + Offline Banner
            AnimatedVisibility(
                visible = !state.isFullscreenMap,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .padding(horizontal = 14.dp, vertical = 10.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    FloatingSearchBarAndShortcuts(
                        query = state.searchQuery,
                        isSearching = state.isSearching,
                        searchFocused = searchFocused,
                        searchFilter = state.searchFilter,
                        searchResults = state.searchResults,
                        searchHistory = state.searchHistory,
                        searchError = state.searchError,
                        weatherReport = state.userLocationWeather ?: state.weatherReport,
                        useFahrenheit = state.settings.useFahrenheit,
                        compassAzimuth = state.compassAzimuth,
                        showCompass = state.settings.showCompass,
                        onQueryChange = viewModel::onSearchQueryChanged,
                        onSearchSubmit = viewModel::submitSearchNow,
                        onFocusChange = { searchFocused = it },
                        onFilterSelected = viewModel::onSearchFilterSelected,
                        onSelectSearchResult = viewModel::selectSearchResult,
                        onSelectHistoryItem = viewModel::selectHistoryItem,
                        onDeleteHistoryItem = viewModel::deleteSearchHistoryItem,
                        onClearAllHistory = viewModel::clearSearchHistory,
                        onNavigateToResult = { result ->
                            viewModel.selectSearchResult(result)
                            viewModel.startRouteToLocation(RouteWaypoint(result.title, result.point))
                        },
                        onOpenWeather = { viewModel.navigateToSection(AppSection.WEATHER) },
                        onOpenDiscover = { viewModel.navigateToSection(AppSection.EXPLORE) },
                        onOpenNavigate = { viewModel.navigateToSection(AppSection.NAVIGATE) },
                        onOpenSaved = { viewModel.navigateToSection(AppSection.SAVED) },
                        onOpenTools = { viewModel.navigateToSection(AppSection.TOOLS) },
                        onOpenSettings = { viewModel.navigateToSection(AppSection.SETTINGS) },
                        friendsLiveCount = friendsLiveLocations.size,
                        isFriendsMapFocus = friendsMapFocus,
                        onToggleFriendsMap = {
                            if (connectViewModel == null) {
                                viewModel.navigateToSection(AppSection.FRIENDS)
                            } else {
                                connectViewModel.setFriendsMapFocus(!friendsMapFocus)
                                if (!friendsMapFocus) {
                                    friendsLiveLocations.firstOrNull()?.let { f ->
                                        viewModel.centerMapOn(GeoPointData(f.latitude, f.longitude), 14.0)
                                    }
                                }
                            }
                        },
                        onOpenFriends = { viewModel.navigateToSection(AppSection.FRIENDS) }
                    )

                    OfflineStatusBanner(isOnline = state.isOnline)

                    // Friends Map / Active Live Location Sharing Banner
                    if (connectViewModel != null && (friendsMapFocus || myLocationShare?.isCurrentlyLive() == true)) {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.96f),
                            tonalElevation = 4.dp,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                    Icon(Icons.Rounded.ShareLocation, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = buildString {
                                            if (friendsMapFocus) append("Friends Map (${friendsLiveLocations.size} live)")
                                            if (myLocationShare?.isCurrentlyLive() == true) {
                                                if (friendsMapFocus) append(" • ")
                                                append("You're sharing (${myLocationShare.remainingMinutes()}m left)")
                                            }
                                        },
                                        style = MaterialTheme.typography.labelLarge
                                    )
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    if (myLocationShare?.isCurrentlyLive() == true) {
                                        TextButton(onClick = { connectViewModel.stopLocationSharing() }) {
                                            Text("Stop", color = MaterialTheme.colorScheme.error)
                                        }
                                    }
                                    if (friendsMapFocus) {
                                        TextButton(onClick = { connectViewModel.setFriendsMapFocus(false) }) {
                                            Text("Show All")
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Active Route Weather Warning Banner on Map Preview
                    val previewWeather = state.routeWeatherReport
                    if (state.activeRoute != null && previewWeather?.hasWeatherWarning == true) {
                        Surface(
                            onClick = { viewModel.navigateToSection(AppSection.NAVIGATE) },
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.96f),
                            tonalElevation = 4.dp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("map_route_weather_warning_banner")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Warning,
                                    contentDescription = "Weather Warning",
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Weather Warning: ${previewWeather.summaryMessage}",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }

                    // Active Tool Banner (Distance / Area / Pick Coordinate / Add Pin)
                    if (state.toolMode != ToolMode.NONE) {
                        ActiveMapToolBanner(
                            state = state,
                            onUndo = viewModel::undoLastMeasurePoint,
                            onClear = viewModel::clearMeasurePoints,
                            onClose = { viewModel.setToolMode(ToolMode.NONE) }
                        )
                    }
                }
            }

            // Right Floating Map Controls
            if (!state.isFullscreenMap) {
                MapFloatingControlsColumn(
                    isFullscreen = state.isFullscreenMap,
                    onToggleFullscreen = viewModel::toggleFullscreenMap,
                    onOpenLayers = { showLayersSheet = true },
                    onCenterLocation = {
                        if (!state.hasLocationPermission) {
                            onRequestLocationPermission()
                        } else {
                            viewModel.centerOnMyLocation()
                        }
                    },
                    isWeatherLayerActive = state.weatherOverlay != WeatherOverlayType.NONE,
                    onToggleWeatherLayer = {
                        if (state.weatherOverlay != WeatherOverlayType.NONE) {
                            showWeatherOverlayCard = false
                        }
                        viewModel.toggleMapWeatherLayer()
                    },
                    onReportIncident = { showReportIncidentDialog = true },
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .padding(end = 14.dp)
                )
            } else {
                SmallFloatingActionButton(
                    onClick = viewModel::toggleFullscreenMap,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .windowInsetsPadding(WindowInsets.safeDrawing)
                        .padding(16.dp)
                        .testTag("exit_fullscreen_button")
                ) {
                    Icon(Icons.Rounded.FullscreenExit, contentDescription = "Exit full screen")
                }
            }

            // Bottom Selected Location Card or Coordinate Footer
            if (!state.isFullscreenMap) {
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (state.selectedCommunityReport != null) {
                        CommunityReportBottomCard(
                            report = state.selectedCommunityReport,
                            onConfirm = { viewModel.confirmCommunityReport(state.selectedCommunityReport.id) },
                            onDirections = {
                                viewModel.startRouteToLocation(
                                    RouteWaypoint(
                                        state.selectedCommunityReport.incidentType.label,
                                        GeoPointData(state.selectedCommunityReport.latitude, state.selectedCommunityReport.longitude)
                                    )
                                )
                                viewModel.dismissCommunityReport()
                            },
                            onDismiss = viewModel::dismissCommunityReport
                        )
                    } else if (selectedFriendLive != null && connectViewModel != null) {
                        FriendLiveLocationBottomCard(
                            share = selectedFriendLive,
                            myLocation = state.gpsReading?.point,
                            useImperialUnits = state.settings.useImperialUnits,
                            onDirections = {
                                viewModel.startRouteToLocation(
                                    RouteWaypoint(
                                        selectedFriendLive.ownerName,
                                        GeoPointData(selectedFriendLive.latitude, selectedFriendLive.longitude)
                                    )
                                )
                                connectViewModel.selectFriendLiveMarker(null)
                            },
                            onMessage = {
                                connectViewModel.openChatWithFriend(
                                    peerUid = selectedFriendLive.ownerUid,
                                    peerName = selectedFriendLive.ownerName,
                                    peerPhoto = selectedFriendLive.ownerPhotoUrl
                                ) {
                                    viewModel.navigateToSection(AppSection.CHAT)
                                }
                                connectViewModel.selectFriendLiveMarker(null)
                            },
                            onVoiceCall = {
                                val hasAudio = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                                val hasCam = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
                                if (hasAudio) {
                                    connectViewModel.startCall(
                                        selectedFriendLive.ownerUid,
                                        selectedFriendLive.ownerName,
                                        selectedFriendLive.ownerPhotoUrl,
                                        CallType.VOICE,
                                        hasCam,
                                        true
                                    )
                                } else {
                                    pendingFriendCall = selectedFriendLive to CallType.VOICE
                                    friendCallPermLauncher.launch(arrayOf(Manifest.permission.RECORD_AUDIO))
                                }
                            },
                            onVideoCall = {
                                val hasAudio = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                                val hasCam = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
                                if (hasAudio && hasCam) {
                                    connectViewModel.startCall(
                                        selectedFriendLive.ownerUid,
                                        selectedFriendLive.ownerName,
                                        selectedFriendLive.ownerPhotoUrl,
                                        CallType.VIDEO,
                                        true,
                                        true
                                    )
                                } else {
                                    pendingFriendCall = selectedFriendLive to CallType.VIDEO
                                    friendCallPermLauncher.launch(arrayOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.CAMERA))
                                }
                            },
                            onDismiss = { connectViewModel.selectFriendLiveMarker(null) }
                        )
                    } else if (state.selectedLocation != null) {
                        SelectedLocationBottomCard(
                            details = state.selectedLocation,
                            useImperial = state.settings.useImperialUnits,
                            onNavigateHere = {
                                viewModel.startRouteToLocation(
                                    RouteWaypoint(state.selectedLocation.title, state.selectedLocation.point)
                                )
                            },
                            onSavePlace = { showSaveDialog = true },
                            onCheckWeather = {
                                viewModel.loadWeatherForPoint(
                                    state.selectedLocation.point,
                                    state.selectedLocation.title
                                )
                                viewModel.navigateToSection(AppSection.WEATHER)
                            },
                            onShareLocation = {
                                shareCoordinates(
                                    context = context,
                                    title = state.selectedLocation.title,
                                    point = state.selectedLocation.point
                                )
                            },
                            onDismiss = viewModel::dismissSelectedLocation
                        )
                    } else if (showWeatherOverlayCard && state.userLocationWeather != null && state.weatherOverlay != WeatherOverlayType.NONE) {
                        MapWeatherOverlayBottomCard(
                            report = state.userLocationWeather,
                            useFahrenheit = state.settings.useFahrenheit,
                            useImperial = state.settings.useImperialUnits,
                            onOpenForecast = {
                                showWeatherOverlayCard = false
                                viewModel.loadWeatherForPoint(
                                    point = state.userLocationWeather.point,
                                    label = state.userLocationWeather.locationLabel,
                                    updateUserLocation = true
                                )
                                viewModel.navigateToSection(AppSection.WEATHER)
                            },
                            onRefresh = { viewModel.refreshUserLocationWeather() },
                            onHideLayer = {
                                showWeatherOverlayCard = false
                                viewModel.selectWeatherOverlay(WeatherOverlayType.NONE)
                            },
                            onDismiss = { showWeatherOverlayCard = false }
                        )
                    } else {
                        // Subtle coordinate & active layer pill at bottom left
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f),
                                tonalElevation = 3.dp
                            ) {
                                Text(
                                    text = "${state.activeLayer.title} • ${
                                        String.format(
                                            Locale.US,
                                            "%.4f, %.4f",
                                            state.mapCenter.latitude,
                                            state.mapCenter.longitude
                                        )
                                    }",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                )
                            }
                            if (!state.hasLocationPermission) {
                                Surface(
                                    onClick = onRequestLocationPermission,
                                    shape = RoundedCornerShape(14.dp),
                                    color = MaterialTheme.colorScheme.primaryContainer
                                ) {
                                    Text(
                                        text = "Enable GPS",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showLayersSheet) {
        MapLayerSelectorSheet(
            activeLayer = state.activeLayer,
            weatherOverlay = state.weatherOverlay,
            onSelectLayer = viewModel::selectMapLayer,
            onSelectWeatherOverlay = viewModel::selectWeatherOverlay,
            onDismiss = { showLayersSheet = false }
        )
    }

    if (showSaveDialog && state.selectedLocation != null) {
        SavePlaceDialog(
            initialName = state.selectedLocation.title,
            initialAddress = state.selectedLocation.subtitle,
            folders = state.folders,
            onDismiss = { showSaveDialog = false },
            onSave = { name, folder, notes, type ->
                viewModel.savePlace(
                    name = name,
                    address = state.selectedLocation.subtitle,
                    point = state.selectedLocation.point,
                    folderName = folder,
                    notes = notes,
                    type = type
                )
                showSaveDialog = false
            }
        )
    }

    if (showReportIncidentDialog) {
        ReportIncidentDialog(
            initialPoint = state.gpsReading?.point ?: state.mapCenter,
            onDismiss = { showReportIncidentDialog = false },
            onSubmit = { type, note, pt ->
                viewModel.submitCommunityReport(type, note, pt)
            }
        )
    }
}

@Composable
private fun ActiveMapToolBanner(
    state: TegasMapUiState,
    onUndo: () -> Unit,
    onClear: () -> Unit,
    onClose: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.96f),
        tonalElevation = 6.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = when (state.toolMode) {
                            ToolMode.ADD_PIN -> Icons.Rounded.AddLocationAlt
                            else -> Icons.Rounded.Straighten
                        },
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = when (state.toolMode) {
                            ToolMode.MEASURE_DISTANCE -> "Measure Distance • Tap points on map"
                            ToolMode.MEASURE_AREA -> "Measure Area • Tap 3+ polygon corners"
                            ToolMode.PICK_COORDINATE -> "Coordinate Picker • Tap anywhere"
                            ToolMode.ADD_PIN -> "Pin Mode • Tap map to drop pin"
                            ToolMode.NONE -> ""
                        },
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                }
                IconButton(onClick = onClose, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Rounded.Close, contentDescription = "Exit tool")
                }
            }

            if (state.toolMode == ToolMode.MEASURE_DISTANCE || state.toolMode == ToolMode.MEASURE_AREA) {
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    val readout = if (state.toolMode == ToolMode.MEASURE_DISTANCE) {
                        "Distance: ${GeoMath.formatDistance(state.measuredDistanceMeters, state.settings.useImperialUnits)} (${state.measurePoints.size} pts)"
                    } else {
                        "Area: ${GeoMath.formatArea(state.measuredAreaSqMeters, state.settings.useImperialUnits)} (${state.measurePoints.size} pts)"
                    }
                    Text(
                        text = readout,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Row {
                        IconButton(onClick = onUndo, modifier = Modifier.size(36.dp)) {
                            Icon(Icons.Rounded.Undo, contentDescription = "Undo point")
                        }
                        TextButton(onClick = onClear) {
                            Text("Clear")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LiveNavigationOverlay(
    state: TegasMapUiState,
    onRecenter: () -> Unit,
    onMinimize: () -> Unit,
    onToggleVoice: () -> Unit,
    onExitNavigation: () -> Unit,
    modifier: Modifier = Modifier
) {
    val route = state.activeRoute ?: return
    val nav = state.navigationState
    val currentStep = route.steps.getOrNull(nav.currentStepIndex)
    val destName = nav.destinationLabel.ifBlank { route.waypoints.lastOrNull()?.label ?: "Destination" }

    Box(modifier = modifier) {
        // Top Turn-by-Turn Instruction Banner
        Column(
            modifier = Modifier.align(Alignment.TopCenter),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Card(
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primary),
                elevation = CardDefaults.cardElevation(defaultElevation = 10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .background(
                            Brush.horizontalGradient(
                                listOf(
                                    MaterialTheme.colorScheme.primary,
                                    MaterialTheme.colorScheme.secondary
                                )
                            )
                        )
                        .padding(16.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = Color.White.copy(alpha = 0.2f),
                            modifier = Modifier.size(52.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = NavigationManeuverUtils.resolveManeuverIcon(
                                        currentStep?.maneuverType ?: "continue",
                                        currentStep?.maneuverModifier
                                    ),
                                    contentDescription = "Next maneuver",
                                    tint = Color.White,
                                    modifier = Modifier.size(32.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = GeoMath.formatDistance(nav.distanceToNextManeuverMeters, state.settings.useImperialUnits),
                                style = MaterialTheme.typography.headlineSmall,
                                color = Color.White,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = currentStep?.instruction ?: "Proceed toward $destName",
                                style = MaterialTheme.typography.titleMedium,
                                color = Color.White.copy(alpha = 0.95f),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (nav.nextStreetName.isNotBlank() && nav.nextStreetName != currentStep?.instruction) {
                                Text(
                                    text = "onto ${nav.nextStreetName}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color.White.copy(alpha = 0.85f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        IconButton(
                            onClick = onToggleVoice,
                            modifier = Modifier
                                .size(40.dp)
                                .testTag("nav_voice_toggle_button")
                        ) {
                            Icon(
                                imageVector = if (state.settings.voiceGuidanceEnabled) {
                                    Icons.AutoMirrored.Rounded.VolumeUp
                                } else {
                                    Icons.AutoMirrored.Rounded.VolumeOff
                                },
                                contentDescription = if (state.settings.voiceGuidanceEnabled) {
                                    "Mute voice guidance"
                                } else {
                                    "Enable voice guidance"
                                },
                                tint = Color.White
                            )
                        }
                        IconButton(
                            onClick = onMinimize,
                            modifier = Modifier.size(40.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.FullscreenExit,
                                contentDescription = "Minimize navigation HUD",
                                tint = Color.White
                            )
                        }
                    }
                    if (nav.isOffRoute || nav.isRecalculating) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.tertiary
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Rounded.Warning, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (nav.isRecalculating) "Off route — recalculating via OSRM…" else "Route deviation detected",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Color.White
                                )
                            }
                        }
                    }
                }
            }

            // Notice with destination info & background mini navigator
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "To: $destName • Mini Navigator stays active in background",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            val topHazard = state.routeWeatherReport?.hazards?.firstOrNull()
            if (topHazard != null) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.95f)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Rounded.Warning,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Weather Warning • ${topHazard.checkpointLabel}: ${topHazard.hazardReason ?: topHazard.conditionTitle}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        // Re-center FAB when user panned away
        if (!nav.autoFollow) {
            FloatingActionButton(
                onClick = onRecenter,
                containerColor = MaterialTheme.colorScheme.surface,
                contentColor = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(bottom = 156.dp)
                    .testTag("nav_recenter_button")
            ) {
                Icon(Icons.Rounded.CenterFocusStrong, contentDescription = "Re-center navigation")
            }
        }

        // Bottom Live Telemetry & Exit HUD
        Card(
            shape = RoundedCornerShape(24.dp),
            elevation = CardDefaults.cardElevation(defaultElevation = 10.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                LinearProgressIndicator(
                    progress = { nav.progressFraction },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                )
                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = GeoMath.formatDuration(nav.remainingDurationSeconds),
                            style = MaterialTheme.typography.headlineSmall,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "${GeoMath.formatDistance(nav.remainingDistanceMeters, state.settings.useImperialUnits)} • ETA ${GeoMath.computeEta(nav.remainingDurationSeconds)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = GeoMath.formatSpeed(nav.currentSpeedMps, state.settings.useImperialUnits),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "${nav.headingDegrees.toInt()}° ${GeoMath.formatCompassDirection(nav.headingDegrees.toInt())}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onMinimize,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.FullscreenExit, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Minimize")
                    }
                    OutlinedButton(
                        onClick = onRecenter,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.MyLocation, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Re-center")
                    }
                    Button(
                        onClick = onExitNavigation,
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("exit_navigation_button")
                    ) {
                        Icon(Icons.Rounded.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("End")
                    }
                }
            }
        }
    }
}

@Composable
fun SavePlaceDialog(
    initialName: String,
    initialAddress: String,
    folders: List<String>,
    onDismiss: () -> Unit,
    onSave: (name: String, folder: String, notes: String, type: SavedPlaceType) -> Unit
) {
    var name by remember { mutableStateOf(initialName) }
    var folder by remember { mutableStateOf(folders.firstOrNull() ?: "General") }
    var notes by remember { mutableStateOf("") }
    var type by remember { mutableStateOf(SavedPlaceType.FAVOURITE) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Save Location") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Place name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text("Type", style = MaterialTheme.typography.labelMedium)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(SavedPlaceType.HOME, SavedPlaceType.WORK, SavedPlaceType.FAVOURITE).forEach { item ->
                        FilterChip(
                            selected = type == item,
                            onClick = { type = item },
                            label = { Text(item.label) }
                        )
                    }
                }
                OutlinedTextField(
                    value = folder,
                    onValueChange = { folder = it },
                    label = { Text("Folder") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Notes (optional)") },
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    text = initialAddress,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2
                )
            }
        },
        confirmButton = {
            Button(onClick = { onSave(name, folder, notes, type) }) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

fun shareCoordinates(context: android.content.Context, title: String, point: GeoPointData) {
    val osmLink = String.format(
        Locale.US,
        "https://www.openstreetmap.org/?mlat=%.5f&mlon=%.5f#map=16/%.5f/%.5f",
        point.latitude,
        point.longitude,
        point.latitude,
        point.longitude
    )
    val text = "$title\nCoordinates: ${String.format(Locale.US, "%.5f, %.5f", point.latitude, point.longitude)}\n$osmLink"
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, "Shared from Tega's Map: $title")
        putExtra(Intent.EXTRA_TEXT, text)
    }
    context.startActivity(Intent.createChooser(intent, "Share location via"))
}
