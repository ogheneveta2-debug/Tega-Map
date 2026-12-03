package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.DirectionsBike
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.DirectionsWalk
import androidx.compose.material.icons.rounded.Eco
import androidx.compose.material.icons.rounded.Fastfood
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.Hotel
import androidx.compose.material.icons.rounded.LocalGasStation
import androidx.compose.material.icons.rounded.LocalPharmacy
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Navigation
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Route
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.Terrain
import androidx.compose.material.icons.rounded.TurnRight
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material.icons.rounded.WbCloudy
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import com.example.R
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.domain.model.AppSection
import com.example.domain.model.ConnectUiState
import com.example.domain.model.FriendshipStatus
import com.example.domain.model.GeoMath
import com.example.domain.model.RouteOption
import com.example.domain.model.RoutePreference
import com.example.domain.model.RouteWaypoint
import com.example.domain.model.RouteWeatherReport
import com.example.domain.model.RouteWeatherStatus
import com.example.domain.model.TravelMode
import com.example.domain.model.WeatherAlertSeverity
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.StandaloneNominatimSearchBar
import com.example.ui.theme.AlertRedColor
import com.example.ui.theme.SafeGreenColor
import com.example.ui.theme.WarnAmberColor
import com.example.ui.viewmodel.ConnectViewModel
import com.example.ui.viewmodel.TegasMapUiState
import com.example.ui.viewmodel.TegasMapViewModel
import java.util.Locale

@Composable
fun NavigationScreen(
    state: TegasMapUiState,
    viewModel: TegasMapViewModel,
    connectViewModel: ConnectViewModel? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var pickingField by remember { mutableStateOf<String?>(null) } // "origin", "destination", "stop"
    var showSaveRouteDialog by remember { mutableStateOf(false) }
    var showShareJourneyDialog by remember { mutableStateOf(false) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) {
        viewModel.startLiveNavigation()
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Card(
                shape = RoundedCornerShape(22.dp),
                elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(148.dp)
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    Image(
                        painter = painterResource(id = R.drawable.img_nav_hero),
                        contentDescription = "Digital Navigation Highway",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    listOf(
                                        Color.Transparent,
                                        Color.Black.copy(alpha = 0.78f)
                                    )
                                )
                            )
                            .padding(14.dp),
                        contentAlignment = Alignment.BottomStart
                    ) {
                        Column {
                            Text(
                                text = "Intelligent GPS Guidance",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                            Text(
                                text = "Dynamic maneuvers • Live traffic & hazard avoidance • Mini Navigator",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.88f)
                            )
                        }
                    }
                }
            }
        }

        item {
            SectionHeader(
                title = "Advanced Route Planner",
                subtitle = "OSRM routing, elevation climb, ETA & Open-Meteo weather inspection",
                trailing = {
                    if (state.routeOptions.isNotEmpty()) {
                        TextButton(onClick = viewModel::clearRoute) {
                            Text("Clear")
                        }
                    }
                }
            )
        }

        // Waypoint Selector + Mode & Strategy Card
        item {
            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 3.dp)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            WaypointSelectorRow(
                                label = "From",
                                value = state.originWaypoint?.label
                                    ?: state.gpsReading?.let { "Current Location" }
                                    ?: "Choose starting point",
                                onClick = { pickingField = "origin" },
                                modifier = Modifier.testTag("route_origin_button")
                            )
                            state.intermediateStops.forEachIndexed { idx, stop ->
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    WaypointSelectorRow(
                                        label = "Stop ${idx + 1}",
                                        value = stop.label,
                                        onClick = {},
                                        modifier = Modifier.weight(1f)
                                    )
                                    IconButton(onClick = { viewModel.removeIntermediateStop(idx) }) {
                                        Icon(Icons.Rounded.Clear, contentDescription = "Remove stop")
                                    }
                                }
                            }
                            WaypointSelectorRow(
                                label = "To",
                                value = state.destinationWaypoint?.label ?: "Choose destination",
                                onClick = { pickingField = "destination" },
                                modifier = Modifier.testTag("route_destination_button")
                            )
                        }
                        IconButton(
                            onClick = viewModel::swapOriginAndDestination,
                            modifier = Modifier.testTag("swap_route_button")
                        ) {
                            Icon(Icons.Rounded.SwapVert, contentDescription = "Swap origin and destination")
                        }
                    }

                    // Travel Mode Chips
                    Text(
                        text = "Travel Mode",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        TravelMode.entries.forEach { mode ->
                            FilterChip(
                                selected = state.selectedTravelMode == mode,
                                onClick = { viewModel.selectTravelMode(mode) },
                                label = { Text(mode.label) },
                                leadingIcon = {
                                    Icon(
                                        imageVector = when (mode) {
                                            TravelMode.DRIVING -> Icons.Rounded.DirectionsCar
                                            TravelMode.WALKING -> Icons.Rounded.DirectionsWalk
                                            TravelMode.CYCLING -> Icons.Rounded.DirectionsBike
                                        },
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                },
                                modifier = Modifier.testTag("travel_mode_${mode.name}")
                            )
                        }
                    }

                    // Route Strategy Preference Toggle (Fastest / Shortest / Eco-Friendly)
                    Text(
                        text = "Route Strategy",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        RoutePreference.entries.forEach { pref ->
                            FilterChip(
                                selected = state.selectedRoutePreference == pref,
                                onClick = { viewModel.selectRoutePreference(pref) },
                                label = { Text(pref.label) },
                                leadingIcon = {
                                    Icon(
                                        imageVector = when (pref) {
                                            RoutePreference.FASTEST -> Icons.Rounded.Bolt
                                            RoutePreference.SHORTEST -> Icons.Rounded.Route
                                            RoutePreference.ECO_FRIENDLY -> Icons.Rounded.Eco
                                        },
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                },
                                modifier = Modifier.testTag("route_pref_${pref.name}")
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { pickingField = "stop" },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Add Stop")
                        }
                        Button(
                            onClick = viewModel::calculateCurrentRoute,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("calculate_route_button")
                        ) {
                            Text("Find Route")
                        }
                    }
                }
            }
        }

        item {
            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Rounded.Bolt,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Intelligent Route Assistant",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Text(
                        text = "Quickly locate amenities along your journey or near destination:",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        AssistChip(
                            onClick = {
                                viewModel.onSearchQueryChanged("gas station")
                                viewModel.submitSearchNow()
                                viewModel.navigateToSection(AppSection.MAP)
                            },
                            label = { Text("Fuel Stations") },
                            leadingIcon = {
                                Icon(Icons.Rounded.LocalGasStation, contentDescription = null, modifier = Modifier.size(16.dp))
                            }
                        )
                        AssistChip(
                            onClick = {
                                viewModel.onSearchQueryChanged("restaurant")
                                viewModel.submitSearchNow()
                                viewModel.navigateToSection(AppSection.MAP)
                            },
                            label = { Text("Food & Dining") },
                            leadingIcon = {
                                Icon(Icons.Rounded.Fastfood, contentDescription = null, modifier = Modifier.size(16.dp))
                            }
                        )
                        AssistChip(
                            onClick = {
                                viewModel.onSearchQueryChanged("hotel")
                                viewModel.submitSearchNow()
                                viewModel.navigateToSection(AppSection.MAP)
                            },
                            label = { Text("Hotels & Rest") },
                            leadingIcon = {
                                Icon(Icons.Rounded.Hotel, contentDescription = null, modifier = Modifier.size(16.dp))
                            }
                        )
                        AssistChip(
                            onClick = {
                                viewModel.onSearchQueryChanged("pharmacy")
                                viewModel.submitSearchNow()
                                viewModel.navigateToSection(AppSection.MAP)
                            },
                            label = { Text("Pharmacies") },
                            leadingIcon = {
                                Icon(Icons.Rounded.LocalPharmacy, contentDescription = null, modifier = Modifier.size(16.dp))
                            }
                        )
                    }
                }
            }
        }

        if (state.isCalculatingRoute) {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(24.dp))
                    Spacer(modifier = Modifier.width(12.dp))
                    Text("Calculating OSRM route & elevation profile…")
                }
            }
        }

        if (state.routeError != null) {
            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.errorContainer
                ) {
                    Text(
                        text = state.routeError,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            }
        }

        if (state.routeOptions.isEmpty() && !state.isCalculatingRoute) {
            if (state.savedRoutes.isNotEmpty()) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Quick-Access Frequent Routes",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            state.savedRoutes.take(8).forEach { saved ->
                                FilterChip(
                                    selected = false,
                                    onClick = { viewModel.loadSavedRoute(saved) },
                                    label = { Text(saved.name) },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = if (saved.pinnedQuickAccess) Icons.Rounded.PushPin else Icons.Rounded.Route,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    },
                                    modifier = Modifier.testTag("nav_quick_route_${saved.id}")
                                )
                            }
                        }
                    }
                }
            }
            item {
                EmptyStateCard(
                    icon = Icons.Rounded.Navigation,
                    title = "Ready to Plan Your Journey",
                    subtitle = "Choose Fastest, Shortest, or Eco-Friendly routing with Open-Meteo elevation gain and route weather checks."
                )
            }
        } else if (state.routeOptions.isNotEmpty()) {
            // Route Alternatives with Elevation Gain + ETA + Strategy Tag
            item {
                Text(
                    text = "Route Options (${state.selectedRoutePreference.label} First)",
                    style = MaterialTheme.typography.titleMedium
                )
            }
            itemsIndexed(state.routeOptions) { idx, option ->
                val selected = idx == state.selectedRouteIndex
                RouteOptionCard(
                    option = option,
                    selected = selected,
                    useImperial = state.settings.useImperialUnits,
                    onClick = { viewModel.selectAlternativeRoute(idx) }
                )
            }

            // Open-Meteo Route Weather Check Card
            item {
                RouteWeatherCheckCard(
                    isLoading = state.isAnalyzingRouteWeather,
                    report = state.routeWeatherReport,
                    error = state.routeWeatherError,
                    useFahrenheit = state.settings.useFahrenheit,
                    onRecheckNow = { viewModel.analyzeActiveRouteWeather(0) }
                )
            }

            // Action Buttons: Preview on Map / Save Route / Share Journey / Start Live Navigation
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilledTonalButton(
                            onClick = { viewModel.navigateToSection(AppSection.MAP) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Map Preview")
                        }
                        FilledTonalButton(
                            onClick = { showSaveRouteDialog = true },
                            modifier = Modifier.testTag("save_route_dialog_button")
                        ) {
                            Icon(Icons.Rounded.BookmarkAdd, contentDescription = "Save route")
                        }
                        if (connectViewModel != null) {
                            FilledTonalButton(
                                onClick = { showShareJourneyDialog = true },
                                modifier = Modifier.testTag("share_active_journey_button")
                            ) {
                                Icon(Icons.Rounded.Group, contentDescription = "Propose shared journey")
                            }
                        }
                        Button(
                            onClick = {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                    ContextCompat.checkSelfPermission(
                                        context,
                                        Manifest.permission.POST_NOTIFICATIONS
                                    ) != PackageManager.PERMISSION_GRANTED
                                ) {
                                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                } else {
                                    viewModel.startLiveNavigation()
                                }
                            },
                            modifier = Modifier
                                .weight(1.3f)
                                .testTag("start_live_navigation_button")
                        ) {
                            Icon(Icons.Rounded.Navigation, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Start")
                        }
                    }
                }
            }

            // Turn-by-Turn Steps
            val active = state.activeRoute
            if (active != null && active.steps.isNotEmpty()) {
                item {
                    Text(
                        text = "Turn-by-Turn Instructions (${active.steps.size} steps)",
                        style = MaterialTheme.typography.titleMedium
                    )
                }
                itemsIndexed(active.steps) { idx, step ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.TurnRight,
                                contentDescription = null,
                                modifier = Modifier.padding(6.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(step.instruction, style = MaterialTheme.typography.bodyMedium)
                            Text(
                                text = "${GeoMath.formatDistance(step.distanceMeters, state.settings.useImperialUnits)} • ${GeoMath.formatDuration(step.durationSeconds)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    if (idx < active.steps.lastIndex) HorizontalDivider()
                }
            }
        }
    }

    if (pickingField != null) {
        WaypointPickerDialog(
            state = state,
            title = when (pickingField) {
                "origin" -> "Select Starting Location"
                "destination" -> "Select Destination"
                else -> "Add Intermediate Stop"
            },
            onDismiss = { pickingField = null },
            onSelected = { wp ->
                when (pickingField) {
                    "origin" -> viewModel.setOriginWaypoint(wp)
                    "destination" -> viewModel.setDestinationWaypoint(wp)
                    else -> viewModel.addIntermediateStop(wp)
                }
                pickingField = null
            }
        )
    }

    if (showSaveRouteDialog && state.activeRoute != null) {
        var routeName by remember { mutableStateOf(state.activeRoute!!.summary) }
        var pinQuickAccess by remember { mutableStateOf(true) }
        AlertDialog(
            onDismissRequest = { showSaveRouteDialog = false },
            title = { Text("Save Favourite Route") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = routeName,
                        onValueChange = { routeName = it },
                        label = { Text("Route name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("save_route_name_input")
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(
                            checked = pinQuickAccess,
                            onCheckedChange = { pinQuickAccess = it }
                        )
                        Text("Pin to Quick Access", style = MaterialTheme.typography.bodyMedium)
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    viewModel.saveCurrentRoute(routeName, pinQuickAccess)
                    showSaveRouteDialog = false
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showSaveRouteDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showShareJourneyDialog && state.activeRoute != null && connectViewModel != null) {
        val friendshipsUi by connectViewModel.friendshipsState.collectAsStateWithLifecycle()
        val activeFriends = remember(friendshipsUi) {
            (friendshipsUi as? ConnectUiState.Success)?.data
                ?.filter { it.parsedStatus() == FriendshipStatus.ACTIVE }
                .orEmpty()
        }
        val active = state.activeRoute!!
        val origWp = active.waypoints.firstOrNull() ?: state.originWaypoint
        val destWp = active.waypoints.lastOrNull() ?: state.destinationWaypoint
        var journeyTitle by remember { mutableStateOf(active.summary) }
        val selectedFriendUids = remember { mutableStateListOf<String>() }

        AlertDialog(
            onDismissRequest = { showShareJourneyDialog = false },
            title = { Text("Propose Shared Journey") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = journeyTitle,
                        onValueChange = { journeyTitle = it },
                        label = { Text("Journey title") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        text = "Everyone selected must agree before the shared journey becomes active.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (activeFriends.isEmpty()) {
                        Text(
                            text = "Add friends in the Friends tab to share a journey.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    } else {
                        activeFriends.forEach { f ->
                            val peerUid = f.peerUid(connectViewModel.currentUserId)
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(
                                    checked = peerUid in selectedFriendUids,
                                    onCheckedChange = { now ->
                                        if (now) selectedFriendUids.add(peerUid) else selectedFriendUids.remove(peerUid)
                                    }
                                )
                                Text(f.peerName(connectViewModel.currentUserId), style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (origWp != null && destWp != null) {
                            val chosen = activeFriends.filter { it.peerUid(connectViewModel.currentUserId) in selectedFriendUids }
                            connectViewModel.proposeSharedJourney(
                                title = journeyTitle,
                                originLabel = origWp.label,
                                destinationLabel = destWp.label,
                                originPoint = origWp.point,
                                destPoint = destWp.point,
                                travelMode = active.mode,
                                selectedFriends = chosen
                            )
                            showShareJourneyDialog = false
                        }
                    },
                    enabled = origWp != null && destWp != null && selectedFriendUids.isNotEmpty()
                ) {
                    Text("Propose")
                }
            },
            dismissButton = {
                TextButton(onClick = { showShareJourneyDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun RouteOptionCard(
    option: RouteOption,
    selected: Boolean,
    useImperial: Boolean,
    onClick: () -> Unit
) {
    val elevGainFormatted = if (useImperial) {
        "+${(option.elevationGainMeters * 3.28084).toInt()} ft climb"
    } else {
        "+${option.elevationGainMeters.toInt()} m climb"
    }

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
        tonalElevation = if (selected) 4.dp else 1.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("route_option_${option.id}")
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (option.preferenceTag == RoutePreference.ECO_FRIENDLY) {
                                SafeGreenColor.copy(alpha = 0.16f)
                            } else {
                                MaterialTheme.colorScheme.secondary.copy(alpha = 0.14f)
                            }
                        ) {
                            Text(
                                text = option.preferenceTag.label,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = if (option.preferenceTag == RoutePreference.ECO_FRIENDLY) {
                                    SafeGreenColor
                                } else {
                                    MaterialTheme.colorScheme.primary
                                },
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                        if (option.ecoScoreLabel.isNotBlank()) {
                            Text(
                                text = option.ecoScoreLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                                else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = option.summary,
                        style = MaterialTheme.typography.titleSmall,
                        color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = GeoMath.formatDuration(option.durationSeconds),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "ETA ${GeoMath.computeEta(option.durationSeconds)}",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Medium,
                        color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                        else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${option.mode.label} • ${GeoMath.formatDistance(option.distanceMeters, useImperial)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                    else MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Rounded.Terrain,
                        contentDescription = null,
                        modifier = Modifier.size(15.dp),
                        tint = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = elevGainFormatted,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium,
                        color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            // Show subtle elevation profile sparkline when selected and profile data exists
            if (selected && option.elevationProfileMeters.size >= 3) {
                RouteElevationSparkline(
                    profileMeters = option.elevationProfileMeters,
                    lineColor = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(38.dp)
                )
            }
        }
    }
}

@Composable
private fun RouteElevationSparkline(
    profileMeters: List<Double>,
    lineColor: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        if (profileMeters.size < 2) return@Canvas
        val minE = profileMeters.minOrNull() ?: 0.0
        val maxE = profileMeters.maxOrNull() ?: 1.0
        val span = (maxE - minE).coerceAtLeast(1.0)
        val stepX = size.width / (profileMeters.size - 1)
        val padY = 4f
        val usableH = (size.height - padY * 2f).coerceAtLeast(1f)

        val linePath = Path()
        val fillPath = Path()

        profileMeters.forEachIndexed { idx, elev ->
            val x = idx * stepX
            val norm = ((elev - minE) / span).toFloat()
            val y = size.height - padY - norm * usableH
            if (idx == 0) {
                linePath.moveTo(x, y)
                fillPath.moveTo(x, size.height)
                fillPath.lineTo(x, y)
            } else {
                linePath.lineTo(x, y)
                fillPath.lineTo(x, y)
            }
        }
        fillPath.lineTo(size.width, size.height)
        fillPath.close()

        drawPath(
            path = fillPath,
            brush = Brush.verticalGradient(
                listOf(lineColor.copy(alpha = 0.28f), lineColor.copy(alpha = 0.02f))
            )
        )
        drawPath(
            path = linePath,
            color = lineColor,
            style = Stroke(width = 3.5f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
    }
}

@Composable
private fun RouteWeatherCheckCard(
    isLoading: Boolean,
    report: RouteWeatherReport?,
    error: String?,
    useFahrenheit: Boolean,
    onRecheckNow: () -> Unit
) {
    val containerColor = when {
        report == null -> MaterialTheme.colorScheme.surface
        report.overallStatus == RouteWeatherStatus.UNFAVORABLE -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.72f)
        report.overallStatus == RouteWeatherStatus.CAUTION -> WarnAmberColor.copy(alpha = 0.16f)
        else -> SafeGreenColor.copy(alpha = 0.12f)
    }

    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = containerColor),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("route_weather_card")
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Icon(
                        imageVector = when (report?.overallStatus) {
                            RouteWeatherStatus.UNFAVORABLE -> Icons.Rounded.Warning
                            RouteWeatherStatus.CAUTION -> Icons.Rounded.Warning
                            RouteWeatherStatus.CLEAR -> Icons.Rounded.CheckCircle
                            null -> Icons.Rounded.WbCloudy
                        },
                        contentDescription = null,
                        tint = when (report?.overallStatus) {
                            RouteWeatherStatus.UNFAVORABLE -> AlertRedColor
                            RouteWeatherStatus.CAUTION -> WarnAmberColor
                            RouteWeatherStatus.CLEAR -> SafeGreenColor
                            null -> MaterialTheme.colorScheme.primary
                        }
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        val cardTitle = when {
                            report == null -> "Open-Meteo Route Weather Check"
                            report.hasWeatherWarning -> "Weather Warning • ${report.overallStatus.label}"
                            else -> report.overallStatus.label
                        }
                        Text(
                            text = cardTitle,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (isLoading) "Inspecting hourly weather along route coordinates…"
                            else report?.summaryMessage ?: (error ?: "Weather verification ready"),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                IconButton(onClick = onRecheckNow, enabled = !isLoading) {
                    if (isLoading) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Re-check route weather")
                    }
                }
            }

            if (report != null && report.checkpoints.isNotEmpty()) {
                // Suggested Alternative Departure Time Callout when weather is unfavorable
                if (report.suggestedDepartureLabel != null) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surface,
                        tonalElevation = 2.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Icon(
                                Icons.Rounded.Schedule,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Suggested Alternative Departure: ${report.suggestedDepartureLabel}",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                report.suggestedDepartureReason?.let { reason ->
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = reason,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }

                // Route Weather Checkpoints Strip
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    report.checkpoints.forEach { cp ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${cp.checkpointLabel} • ${cp.etaLabel}",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = cp.hazardReason ?: cp.conditionTitle,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (cp.isUnfavorable) {
                                            if (cp.severity == WeatherAlertSeverity.SEVERE) AlertRedColor else WarnAmberColor
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        }
                                    )
                                }
                                Text(
                                    text = "${GeoMath.formatTemperature(cp.temperatureCelsius, useFahrenheit)} • ${cp.windSpeedKmh.toInt()} km/h",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WaypointSelectorRow(
    label: String,
    value: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.width(54.dp)
            )
            Text(
                text = value,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun WaypointPickerDialog(
    state: TegasMapUiState,
    title: String,
    onDismiss: () -> Unit,
    onSelected: (RouteWaypoint) -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                StandaloneNominatimSearchBar(
                    placeholder = "Search address, place, or lat, lng…",
                    onResultSelected = { res ->
                        onSelected(RouteWaypoint(res.title, res.point))
                    }
                )

                if (state.gpsReading != null) {
                    Surface(
                        onClick = {
                            onSelected(RouteWaypoint("Current Location", state.gpsReading.point))
                        },
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Rounded.MyLocation, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Use Current GPS Location", style = MaterialTheme.typography.titleSmall)
                        }
                    }
                }

                Surface(
                    onClick = {
                        onSelected(RouteWaypoint("Map Center", state.mapCenter))
                    },
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.Place, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Use Current Map Center", style = MaterialTheme.typography.bodyMedium)
                    }
                }

                if (state.savedPlaces.isNotEmpty()) {
                    Text("Saved Places", style = MaterialTheme.typography.labelMedium)
                    state.savedPlaces.take(4).forEach { saved ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onSelected(
                                        RouteWaypoint(
                                            saved.name,
                                            com.example.domain.model.GeoPointData(saved.latitude, saved.longitude)
                                        )
                                    )
                                }
                                .padding(vertical = 6.dp)
                        ) {
                            Text("${saved.name} (${saved.type.label})", style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}
