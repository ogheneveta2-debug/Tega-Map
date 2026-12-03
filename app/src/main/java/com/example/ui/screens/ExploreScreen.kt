package com.example.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.Attractions
import androidx.compose.material.icons.rounded.Commute
import androidx.compose.material.icons.rounded.Construction
import androidx.compose.material.icons.rounded.Directions
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Flight
import androidx.compose.material.icons.rounded.Hotel
import androidx.compose.material.icons.rounded.List
import androidx.compose.material.icons.rounded.LocalAtm
import androidx.compose.material.icons.rounded.LocalGasStation
import androidx.compose.material.icons.rounded.LocalHospital
import androidx.compose.material.icons.rounded.LocalPharmacy
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Park
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.ShoppingBag
import androidx.compose.material.icons.rounded.ShoppingCart
import androidx.compose.material.icons.rounded.Traffic
import androidx.compose.material.icons.rounded.Train
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.model.GeoMath
import com.example.domain.model.PoiCategory
import com.example.domain.model.PoiPlace
import com.example.domain.model.RouteWaypoint
import com.example.domain.model.TransportFeatureType
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.OsmMapView
import com.example.ui.viewmodel.TegasMapUiState
import com.example.ui.viewmodel.TegasMapViewModel

@Composable
fun ExploreScreen(
    state: TegasMapUiState,
    viewModel: TegasMapViewModel,
    modifier: Modifier = Modifier
) {
    var selectedTab by remember { mutableIntStateOf(0) } // 0 = Discover POIs, 1 = Traffic & Transport
    var filterQuery by remember { mutableStateOf("") }

    Column(modifier = modifier.fillMaxSize()) {
        // Hero Header with bundled topographic artwork
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(132.dp)
        ) {
            Image(
                painter = painterResource(id = R.drawable.img_hero_explore_1796205496003),
                contentDescription = "Tega's Discover topographic banner",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                Color.Black.copy(alpha = 0.25f),
                                Color.Black.copy(alpha = 0.72f)
                            )
                        )
                    )
            )
            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(horizontal = 18.dp, vertical = 14.dp)
            ) {
                Text(
                    text = "Tega's Discover",
                    style = MaterialTheme.typography.headlineMedium,
                    color = Color.White
                )
                Text(
                    text = "Live OpenStreetMap places, transit stops & road works nearby",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.85f)
                )
            }
        }

        TabRow(selectedTabIndex = selectedTab) {
            Tab(
                selected = selectedTab == 0,
                onClick = { selectedTab = 0 },
                text = { Text("Nearby Places") },
                icon = { Icon(Icons.Rounded.Explore, contentDescription = null) }
            )
            Tab(
                selected = selectedTab == 1,
                onClick = {
                    selectedTab = 1
                    if (state.transportFeatures.isEmpty()) viewModel.loadTransportAndRoadInfo()
                },
                text = { Text("Transport & Roads") },
                icon = { Icon(Icons.Rounded.Traffic, contentDescription = null) }
            )
        }

        if (selectedTab == 0) {
            // Category Chips (16 categories)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                PoiCategory.entries.forEach { category ->
                    FilterChip(
                        selected = state.selectedPoiCategory == category,
                        onClick = { viewModel.loadNearbyPois(category) },
                        label = { Text(category.label) },
                        leadingIcon = {
                            Icon(
                                imageVector = categoryIcon(category),
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        modifier = Modifier.testTag("poi_cat_${category.name}")
                    )
                }
            }

            // Filter + Map/List Toggle
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = filterQuery,
                    onValueChange = { filterQuery = it },
                    placeholder = { Text("Filter ${state.selectedPoiCategory.label.lowercase()}…") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                SingleChoiceSegmentedButtonRow {
                    SegmentedButton(
                        selected = !state.isDiscoverMapView,
                        onClick = { viewModel.toggleDiscoverViewMode(false) },
                        shape = SegmentedButtonDefaults.itemShape(0, 2),
                        icon = { Icon(Icons.Rounded.List, contentDescription = "List view", modifier = Modifier.size(18.dp)) }
                    ) { Text("List") }
                    SegmentedButton(
                        selected = state.isDiscoverMapView,
                        onClick = { viewModel.toggleDiscoverViewMode(true) },
                        shape = SegmentedButtonDefaults.itemShape(1, 2),
                        icon = { Icon(Icons.Rounded.Map, contentDescription = "Map view", modifier = Modifier.size(18.dp)) }
                    ) { Text("Map") }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            val filteredPois = remember(state.discoverPois, filterQuery) {
                if (filterQuery.isBlank()) state.discoverPois
                else state.discoverPois.filter {
                    it.name.contains(filterQuery, ignoreCase = true) ||
                        it.address.contains(filterQuery, ignoreCase = true)
                }
            }

            if (state.isLoadingPois) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator()
                        Spacer(modifier = Modifier.height(10.dp))
                        Text("Querying Overpass API nearby…", style = MaterialTheme.typography.bodyMedium)
                    }
                }
            } else if (state.isDiscoverMapView) {
                Box(modifier = Modifier.fillMaxSize()) {
                    OsmMapView(
                        modifier = Modifier.fillMaxSize(),
                        initialCenter = state.gpsReading?.point ?: state.mapCenter,
                        initialZoom = 14.5,
                        cameraRequest = state.cameraRequest,
                        activeLayer = state.activeLayer,
                        weatherOverlay = state.weatherOverlay,
                        rainRadarFrame = state.rainRadarFrame,
                        mapRotationEnabled = state.settings.mapRotationEnabled,
                        showScaleBar = state.settings.showScaleBar,
                        gpsReading = state.gpsReading,
                        selectedLocation = state.selectedLocation,
                        pois = filteredPois,
                        savedPlaces = state.savedPlaces,
                        customPins = state.customPins,
                        routeOptions = state.routeOptions,
                        selectedRouteIndex = state.selectedRouteIndex,
                        toolMode = state.toolMode,
                        measurePoints = state.measurePoints,
                        userLocationWeather = state.userLocationWeather,
                        useFahrenheit = state.settings.useFahrenheit,
                        onSingleTap = {},
                        onLongPress = {},
                        onViewportChanged = { _, _ -> },
                        onUserTouchGesture = {},
                        onPoiClick = { poi -> viewModel.selectPoiOnMap(poi) },
                        onCustomPinMoved = { _, _ -> }
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (filteredPois.isEmpty()) {
                        item {
                            EmptyStateCard(
                                icon = categoryIcon(state.selectedPoiCategory),
                                title = state.poiError ?: "Discover Nearby Places",
                                subtitle = "Tap a category or refresh around your current map center to fetch real OpenStreetMap venues.",
                                action = {
                                    Button(onClick = { viewModel.loadNearbyPois(state.selectedPoiCategory) }) {
                                        Text("Search Nearby")
                                    }
                                }
                            )
                        }
                    } else {
                        items(filteredPois, key = { it.id }) { poi ->
                            PoiCard(
                                poi = poi,
                                useImperial = state.settings.useImperialUnits,
                                onViewOnMap = { viewModel.selectPoiOnMap(poi) },
                                onNavigate = {
                                    viewModel.startRouteToLocation(RouteWaypoint(poi.name, poi.point))
                                }
                            )
                        }
                    }
                }
            }
        } else {
            // Traffic & Transport Information Tab
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f)
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Text(
                                text = "Static OSM Infrastructure vs. Live Congestion",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Public transport stops, road construction tags, and access barriers are fetched live from OpenStreetMap Overpass. Real-time vehicle congestion speeds are not simulated when no commercial live traffic feed is connected.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            FilledTonalButton(onClick = viewModel::loadTransportAndRoadInfo) {
                                Text("Refresh Around Map Center")
                            }
                        }
                    }
                }

                if (state.isLoadingTransport) {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(28.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator()
                        }
                    }
                } else if (state.transportFeatures.isEmpty()) {
                    item {
                        EmptyStateCard(
                            icon = Icons.Rounded.Commute,
                            title = state.transportError ?: "No Transport Features Loaded",
                            subtitle = "Query nearby rail/bus stations, OSM road construction zones, and access barriers."
                        )
                    }
                } else {
                    items(state.transportFeatures, key = { it.id }) { feature ->
                        Card(
                            shape = RoundedCornerShape(18.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = when (feature.type) {
                                        TransportFeatureType.TRANSIT_STATION -> Icons.Rounded.Train
                                        TransportFeatureType.ROAD_CONSTRUCTION -> Icons.Rounded.Construction
                                        TransportFeatureType.ROAD_RESTRICTION -> Icons.Rounded.Traffic
                                    },
                                    contentDescription = feature.type.label,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(feature.name, style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        "${feature.type.label} • ${feature.description}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text(
                                    text = GeoMath.formatDistance(feature.distanceMeters, state.settings.useImperialUnits),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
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
private fun PoiCard(
    poi: PoiPlace,
    useImperial: Boolean,
    onViewOnMap: () -> Unit,
    onNavigate: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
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
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.size(40.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = categoryIcon(poi.category),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = poi.name,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = poi.address,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = GeoMath.formatDistance(poi.distanceMeters, useImperial),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold
                )
            }

            val extras = listOfNotNull(
                poi.openingHours?.let { "Hours: $it" },
                poi.phone?.let { "Tel: $it" },
                poi.website
            )
            if (extras.isNotEmpty()) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = extras.joinToString("  •  "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalButton(onClick = onViewOnMap, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Rounded.Place, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("View Map")
                }
                Button(onClick = onNavigate, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Rounded.Directions, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Directions")
                }
            }
        }
    }
}

private fun categoryIcon(category: PoiCategory): ImageVector = when (category) {
    PoiCategory.RESTAURANT -> Icons.Rounded.Restaurant
    PoiCategory.HOTEL -> Icons.Rounded.Hotel
    PoiCategory.HOSPITAL -> Icons.Rounded.LocalHospital
    PoiCategory.PHARMACY -> Icons.Rounded.LocalPharmacy
    PoiCategory.SHOPPING_CENTRE -> Icons.Rounded.ShoppingBag
    PoiCategory.SUPERMARKET -> Icons.Rounded.ShoppingCart
    PoiCategory.FUEL_STATION -> Icons.Rounded.LocalGasStation
    PoiCategory.AIRPORT -> Icons.Rounded.Flight
    PoiCategory.SCHOOL -> Icons.Rounded.School
    PoiCategory.BANK -> Icons.Rounded.AccountBalance
    PoiCategory.ATM -> Icons.Rounded.LocalAtm
    PoiCategory.PARK -> Icons.Rounded.Park
    PoiCategory.TOURIST_ATTRACTION -> Icons.Rounded.Attractions
    PoiCategory.TRANSPORT_STATION -> Icons.Rounded.Train
    PoiCategory.GOVERNMENT -> Icons.Rounded.AccountBalance
    PoiCategory.ENTERTAINMENT -> Icons.Rounded.Movie
}
