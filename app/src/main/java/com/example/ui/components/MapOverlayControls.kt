package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Air
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Bookmarks
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Directions
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Navigation
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.ShareLocation
import androidx.compose.material.icons.rounded.ThumbUp
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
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
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import com.example.domain.model.CommunityIncidentType
import com.example.domain.model.CommunityReport
import com.example.domain.model.GeoPointData
import androidx.compose.ui.unit.dp
import com.example.data.local.SearchHistoryEntity
import com.example.domain.model.GeoMath
import com.example.domain.model.MapLayerType
import com.example.domain.model.RouteWeatherReport
import com.example.domain.model.RouteWeatherStatus
import com.example.domain.model.SearchCategoryFilter
import com.example.domain.model.SearchResult
import com.example.domain.model.SelectedLocationDetails
import com.example.domain.model.WeatherOverlayType
import com.example.domain.model.WeatherReport
import com.example.domain.model.WmoCodeMapper
import java.util.Locale

@Composable
fun FloatingSearchBarAndShortcuts(
    query: String,
    isSearching: Boolean,
    searchFocused: Boolean,
    searchFilter: SearchCategoryFilter,
    searchResults: List<SearchResult>,
    searchHistory: List<SearchHistoryEntity>,
    searchError: String?,
    weatherReport: WeatherReport?,
    useFahrenheit: Boolean,
    compassAzimuth: Float,
    showCompass: Boolean,
    onQueryChange: (String) -> Unit,
    onSearchSubmit: () -> Unit,
    onFocusChange: (Boolean) -> Unit,
    onFilterSelected: (SearchCategoryFilter) -> Unit,
    onSelectSearchResult: (SearchResult) -> Unit,
    onSelectHistoryItem: (SearchHistoryEntity) -> Unit,
    onDeleteHistoryItem: (String) -> Unit,
    onClearAllHistory: () -> Unit,
    onNavigateToResult: (SearchResult) -> Unit,
    onOpenWeather: () -> Unit,
    onOpenDiscover: () -> Unit,
    onOpenNavigate: () -> Unit,
    onOpenSaved: () -> Unit,
    onOpenTools: () -> Unit,
    onOpenSettings: () -> Unit,
    friendsLiveCount: Int = 0,
    isFriendsMapFocus: Boolean = false,
    onToggleFriendsMap: () -> Unit = {},
    onOpenFriends: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxWidth()) {
        NominatimSearchBar(
            query = query,
            onQueryChange = onQueryChange,
            onSearchSubmit = onSearchSubmit,
            isSearching = isSearching,
            isExpanded = searchFocused,
            onExpandedChange = onFocusChange,
            results = searchResults,
            onSelectResult = onSelectSearchResult,
            searchFilter = searchFilter,
            onFilterSelected = onFilterSelected,
            searchHistory = searchHistory,
            onSelectHistoryItem = onSelectHistoryItem,
            onDeleteHistoryItem = onDeleteHistoryItem,
            onClearAllHistory = onClearAllHistory,
            onNavigateToResult = onNavigateToResult,
            errorMessage = searchError,
            onRetrySearch = onSearchSubmit
        )

        // Quick Shortcut Pills & Weather Summary Strip
        AnimatedVisibility(visible = !searchFocused) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(top = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Weather Pill
                Surface(
                    onClick = onOpenWeather,
                    shape = RoundedCornerShape(18.dp),
                    tonalElevation = 4.dp,
                    shadowElevation = 4.dp,
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
                    modifier = Modifier.testTag("weather_summary_pill")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (weatherReport != null) {
                            WeatherConditionIcon(
                                weatherCode = weatherReport.weatherCode,
                                isDay = weatherReport.isDay,
                                modifier = Modifier.size(18.dp),
                                tint = MaterialTheme.colorScheme.tertiary
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = GeoMath.formatTemperature(weatherReport.temperatureCelsius, useFahrenheit),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.WbSunny,
                                contentDescription = "Weather",
                                tint = MaterialTheme.colorScheme.tertiary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Weather", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }

                // Compass Pill
                if (showCompass) {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        tonalElevation = 4.dp,
                        shadowElevation = 4.dp,
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Navigation,
                                contentDescription = "Compass heading",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier
                                    .size(16.dp)
                                    .rotate(-compassAzimuth)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "${compassAzimuth.toInt()}° ${GeoMath.formatCompassDirection(compassAzimuth.toInt())}",
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                    }
                }

                FilterChip(
                    selected = isFriendsMapFocus,
                    onClick = onToggleFriendsMap,
                    label = {
                        Text(if (friendsLiveCount > 0) "Friends Map ($friendsLiveCount)" else "Friends Map")
                    },
                    leadingIcon = {
                        Icon(Icons.Rounded.ShareLocation, contentDescription = null, modifier = Modifier.size(18.dp))
                    },
                    modifier = Modifier.testTag("shortcut_friends_map")
                )
                AssistChip(
                    onClick = onOpenFriends,
                    label = { Text("Friends") },
                    leadingIcon = {
                        Icon(Icons.Rounded.Group, contentDescription = null, modifier = Modifier.size(18.dp))
                    },
                    modifier = Modifier.testTag("shortcut_friends")
                )
                AssistChip(
                    onClick = onOpenNavigate,
                    label = { Text("Directions") },
                    leadingIcon = {
                        Icon(Icons.Rounded.Directions, contentDescription = null, modifier = Modifier.size(18.dp))
                    },
                    modifier = Modifier.testTag("shortcut_navigate")
                )
                AssistChip(
                    onClick = onOpenDiscover,
                    label = { Text("Nearby") },
                    leadingIcon = {
                        Icon(Icons.Rounded.Explore, contentDescription = null, modifier = Modifier.size(18.dp))
                    },
                    modifier = Modifier.testTag("shortcut_discover")
                )
                AssistChip(
                    onClick = onOpenSaved,
                    label = { Text("Saved") },
                    leadingIcon = {
                        Icon(Icons.Rounded.Bookmarks, contentDescription = null, modifier = Modifier.size(18.dp))
                    },
                    modifier = Modifier.testTag("shortcut_saved")
                )
                AssistChip(
                    onClick = onOpenTools,
                    label = { Text("Tools") },
                    leadingIcon = {
                        Icon(Icons.Rounded.Build, contentDescription = null, modifier = Modifier.size(18.dp))
                    },
                    modifier = Modifier.testTag("shortcut_tools")
                )
                AssistChip(
                    onClick = onOpenSettings,
                    label = { Text("Settings") },
                    leadingIcon = {
                        Icon(Icons.Rounded.Settings, contentDescription = null, modifier = Modifier.size(18.dp))
                    },
                    modifier = Modifier.testTag("shortcut_settings")
                )
            }
        }
    }
}

@Composable
fun MapFloatingControlsColumn(
    isFullscreen: Boolean,
    onToggleFullscreen: () -> Unit,
    onOpenLayers: () -> Unit,
    onCenterLocation: () -> Unit,
    modifier: Modifier = Modifier,
    isWeatherLayerActive: Boolean = false,
    onToggleWeatherLayer: (() -> Unit)? = null,
    onReportIncident: (() -> Unit)? = null
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(10.dp),
        horizontalAlignment = Alignment.End
    ) {
        if (onReportIncident != null) {
            SmallFloatingActionButton(
                onClick = onReportIncident,
                containerColor = MaterialTheme.colorScheme.errorContainer,
                contentColor = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.testTag("report_incident_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Warning,
                    contentDescription = "Report road incident"
                )
            }
        }
        if (onToggleWeatherLayer != null) {
            SmallFloatingActionButton(
                onClick = onToggleWeatherLayer,
                containerColor = if (isWeatherLayerActive) {
                    MaterialTheme.colorScheme.tertiaryContainer
                } else {
                    MaterialTheme.colorScheme.surface
                },
                contentColor = if (isWeatherLayerActive) {
                    MaterialTheme.colorScheme.onTertiaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
                modifier = Modifier.testTag("weather_layer_toggle_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.WbSunny,
                    contentDescription = if (isWeatherLayerActive) {
                        "Hide Open-Meteo map weather layer"
                    } else {
                        "Show Open-Meteo map weather layer"
                    }
                )
            }
        }
        SmallFloatingActionButton(
            onClick = onToggleFullscreen,
            containerColor = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.testTag("fullscreen_map_button")
        ) {
            Icon(
                imageVector = if (isFullscreen) Icons.Rounded.FullscreenExit else Icons.Rounded.Fullscreen,
                contentDescription = if (isFullscreen) "Exit full screen" else "Full screen map"
            )
        }
        SmallFloatingActionButton(
            onClick = onOpenLayers,
            containerColor = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.testTag("map_layers_button")
        ) {
            Icon(Icons.Rounded.Layers, contentDescription = "Select map layer")
        }
        FloatingActionButton(
            onClick = onCenterLocation,
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            modifier = Modifier.testTag("my_location_fab")
        ) {
            Icon(Icons.Rounded.MyLocation, contentDescription = "Center on my location")
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MapLayerSelectorSheet(
    activeLayer: MapLayerType,
    weatherOverlay: WeatherOverlayType,
    onSelectLayer: (MapLayerType) -> Unit,
    onSelectWeatherOverlay: (WeatherOverlayType) -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("Map Style & Layers", style = MaterialTheme.typography.headlineSmall)
            Text(
                "Switching layers preserves your selected location and active route.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            MapLayerType.entries.forEach { layer ->
                val selected = layer == activeLayer
                Surface(
                    onClick = { onSelectLayer(layer) },
                    shape = RoundedCornerShape(16.dp),
                    color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("layer_option_${layer.name}")
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = layer.title,
                                style = MaterialTheme.typography.titleMedium,
                                color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = layer.subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f) else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (selected) {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primary
                            ) {
                                Text(
                                    text = "Active",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(4.dp))
            Text("Weather Layer (Open-Meteo & Radar)", style = MaterialTheme.typography.titleMedium)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                WeatherOverlayType.entries.forEach { overlay ->
                    FilterChip(
                        selected = weatherOverlay == overlay,
                        onClick = { onSelectWeatherOverlay(overlay) },
                        label = { Text(overlay.title) },
                        modifier = Modifier.testTag("weather_overlay_${overlay.name}")
                    )
                }
            }
        }
    }
}

@Composable
fun SelectedLocationBottomCard(
    details: SelectedLocationDetails,
    useImperial: Boolean,
    onNavigateHere: () -> Unit,
    onSavePlace: () -> Unit,
    onCheckWeather: () -> Unit,
    onShareLocation: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = true,
        enter = slideInVertically { it } + fadeIn(),
        exit = slideOutVertically { it } + fadeOut(),
        modifier = modifier
    ) {
        Card(
            shape = RoundedCornerShape(24.dp),
            elevation = CardDefaults.cardElevation(defaultElevation = 10.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = details.title,
                            style = MaterialTheme.typography.titleLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = details.subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(
                                text = String.format(
                                    Locale.US,
                                    "%.5f, %.5f",
                                    details.point.latitude,
                                    details.point.longitude
                                ),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                            details.elevationMeters?.let { elev ->
                                val elevText = if (useImperial) "${(elev * 3.28084).toInt()} ft" else "${elev.toInt()} m"
                                Text(
                                    text = "Elev $elevText",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.tertiary
                                )
                            }
                        }
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close location card")
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = onNavigateHere,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("selected_navigate_button")
                    ) {
                        Icon(Icons.Rounded.Directions, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Route")
                    }
                    FilledTonalButton(
                        onClick = onSavePlace,
                        modifier = Modifier.testTag("selected_save_button")
                    ) {
                        Icon(Icons.Rounded.BookmarkAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Save")
                    }
                    FilledTonalIconButton(onClick = onCheckWeather) {
                        Icon(Icons.Rounded.WbSunny, contentDescription = "Weather here")
                    }
                    FilledTonalIconButton(onClick = onShareLocation) {
                        Icon(Icons.Rounded.Share, contentDescription = "Share location")
                    }
                }
            }
        }
    }
}

@Composable
fun CommunityReportBottomCard(
    report: CommunityReport,
    onConfirm: () -> Unit,
    onDirections: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = true,
        enter = slideInVertically { it } + fadeIn(),
        exit = slideOutVertically { it } + fadeOut(),
        modifier = modifier
    ) {
        Card(
            shape = RoundedCornerShape(24.dp),
            elevation = CardDefaults.cardElevation(defaultElevation = 10.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surface
            ),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.errorContainer
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Warning,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier
                                    .size(32.dp)
                                    .padding(6.dp)
                            )
                        }
                        Column {
                            Text(
                                text = report.incidentType.label,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Reported by ${report.reporterName} • ${report.minutesAgo()}m ago",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close")
                    }
                }

                if (report.note.isNotBlank()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = report.note,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilledTonalButton(
                        onClick = onConfirm,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("confirm_incident_button")
                    ) {
                        Icon(Icons.Rounded.ThumbUp, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Still There (${report.confirmCount})")
                    }
                    Button(
                        onClick = onDirections,
                        modifier = Modifier.testTag("incident_avoid_route_button")
                    ) {
                        Icon(Icons.Rounded.Directions, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Route / View")
                    }
                }
            }
        }
    }
}

@Composable
fun ReportIncidentDialog(
    initialPoint: GeoPointData,
    onDismiss: () -> Unit,
    onSubmit: (CommunityIncidentType, String, GeoPointData) -> Unit
) {
    var selectedType by remember { mutableStateOf(CommunityIncidentType.TRAFFIC_JAM) }
    var note by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Rounded.Warning,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(24.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text("Report Road Incident")
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    "Select the type of traffic or road hazard at this location:",
                    style = MaterialTheme.typography.bodyMedium
                )
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    CommunityIncidentType.entries.forEach { type ->
                        FilterChip(
                            selected = selectedType == type,
                            onClick = { selectedType = type },
                            label = { Text(type.label) },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("Details (optional)") },
                    placeholder = { Text("e.g. Lane blocked, slow moving...") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSubmit(selectedType, note, initialPoint)
                    onDismiss()
                },
                modifier = Modifier.testTag("submit_report_button")
            ) {
                Text("Submit Report")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@Composable
fun MapWeatherOverlayBottomCard(
    report: WeatherReport,
    useFahrenheit: Boolean,
    useImperial: Boolean,
    onOpenForecast: () -> Unit,
    onRefresh: () -> Unit,
    onHideLayer: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = true,
        enter = slideInVertically { it } + fadeIn(),
        exit = slideOutVertically { it } + fadeOut(),
        modifier = modifier
    ) {
        Card(
            shape = RoundedCornerShape(24.dp),
            elevation = CardDefaults.cardElevation(defaultElevation = 10.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("weather_overlay_card")
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.tertiaryContainer,
                            modifier = Modifier.size(46.dp)
                        ) {
                            WeatherConditionIcon(
                                weatherCode = report.weatherCode,
                                isDay = report.isDay,
                                tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${GeoMath.formatTemperature(report.temperatureCelsius, useFahrenheit)} • ${report.conditionTitle}",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${report.locationLabel} • Feels ${GeoMath.formatTemperature(report.feelsLikeCelsius, useFahrenheit)} • ${report.sourceName}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("weather_overlay_close_button")
                    ) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close weather card")
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.WaterDrop,
                                contentDescription = "Precipitation",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = WmoCodeMapper.formatMapPrecipSummary(
                                    precipitationMm = report.precipitationMm,
                                    rainProbabilityPercent = report.rainProbabilityPercent,
                                    weatherCode = report.weatherCode
                                ),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }

                    val windText = if (useImperial) {
                        "${(report.windSpeedKmh * 0.621371).toInt()} mph"
                    } else {
                        "${report.windSpeedKmh.toInt()} km/h"
                    }
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Air,
                                contentDescription = "Wind speed",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "$windText • ${report.humidityPercent}% RH",
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = onOpenForecast,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("weather_overlay_forecast_button")
                    ) {
                        Icon(Icons.Rounded.WbSunny, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Forecast")
                    }
                    FilledTonalIconButton(
                        onClick = onRefresh,
                        modifier = Modifier.testTag("weather_overlay_refresh_button")
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Refresh Open-Meteo weather")
                    }
                    FilledTonalButton(
                        onClick = onHideLayer,
                        modifier = Modifier.testTag("weather_overlay_hide_button")
                    ) {
                        Icon(Icons.Rounded.VisibilityOff, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Hide")
                    }
                }
            }
        }
    }
}

@Composable
fun RouteWeatherWarningDialog(
    report: RouteWeatherReport,
    useFahrenheit: Boolean,
    onViewRoutePlanner: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("route_weather_warning_dialog"),
        icon = {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.errorContainer,
                modifier = Modifier.size(48.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Warning,
                    contentDescription = "Weather Warning",
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(10.dp)
                )
            }
        },
        title = {
            Text(
                text = "Weather Warning",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.error
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = report.summaryMessage,
                    style = MaterialTheme.typography.bodyMedium
                )
                report.hazards.take(4).forEach { cp ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Text(
                                text = "${cp.checkpointLabel} • ETA ${cp.etaLabel}",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "${cp.hazardReason ?: cp.conditionTitle} (${GeoMath.formatTemperature(cp.temperatureCelsius, useFahrenheit)})",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                        }
                    }
                }
                report.suggestedDepartureLabel?.let { suggestion ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Text(
                                text = "Safer Departure: $suggestion",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            report.suggestedDepartureReason?.let { reason ->
                                Text(
                                    text = reason,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onDismiss,
                modifier = Modifier.testTag("weather_warning_acknowledge_button")
            ) {
                Text("Acknowledge")
            }
        },
        dismissButton = {
            TextButton(onClick = onViewRoutePlanner) {
                Text("Route Details")
            }
        }
    )
}
