package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Directions
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Route
import androidx.compose.material.icons.rounded.Work
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.model.AppSection
import com.example.domain.model.GeoMath
import com.example.domain.model.GeoPointData
import com.example.domain.model.RouteWaypoint
import com.example.domain.model.SavedPlace
import com.example.domain.model.SavedPlaceType
import com.example.domain.model.SavedRoute
import com.example.domain.model.SearchResult
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.SectionHeader
import com.example.ui.viewmodel.TegasMapUiState
import com.example.ui.viewmodel.TegasMapViewModel

@Composable
fun SavedScreen(
    state: TegasMapUiState,
    viewModel: TegasMapViewModel,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var selectedTab by remember { mutableIntStateOf(0) } // 0 = Places, 1 = Routes
    var selectedFolder by remember { mutableStateOf("All") }
    var searchFilter by remember { mutableStateOf("") }
    var routeSearchFilter by remember { mutableStateOf("") }
    var editingPlace by remember { mutableStateOf<SavedPlace?>(null) }
    var renamingRoute by remember { mutableStateOf<SavedRoute?>(null) }
    var showNewFolderDialog by remember { mutableStateOf(false) }

    // SAF GeoJSON Export
    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/geo+json")
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { stream ->
                    stream.write(viewModel.buildGeoJsonExportString().toByteArray())
                }
                viewModel.showStatus("Exported saved places to GeoJSON.")
            }.onFailure { err ->
                viewModel.showStatus("Export error: ${err.localizedMessage}")
            }
        }
    }

    // SAF GeoJSON Import
    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
            }.onSuccess { text ->
                if (!text.isNullOrBlank()) viewModel.importGeoJson(text)
            }.onFailure { err ->
                viewModel.showStatus("Import error: ${err.localizedMessage}")
            }
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
            SectionHeader(
                title = "Personal Map",
                subtitle = "${state.savedPlaces.size} saved places • ${state.savedRoutes.size} routes",
                trailing = {
                    Row {
                        IconButton(
                            onClick = { importLauncher.launch(arrayOf("application/json", "application/geo+json", "*/*")) },
                            modifier = Modifier.testTag("import_geojson_button")
                        ) {
                            Icon(Icons.Rounded.FileUpload, contentDescription = "Import GeoJSON")
                        }
                        IconButton(
                            onClick = { exportLauncher.launch("tegas_map_places.geojson") },
                            modifier = Modifier.testTag("export_geojson_button")
                        ) {
                            Icon(Icons.Rounded.FileDownload, contentDescription = "Export GeoJSON")
                        }
                    }
                }
            )
        }

        TabRow(selectedTabIndex = selectedTab) {
            Tab(
                selected = selectedTab == 0,
                onClick = { selectedTab = 0 },
                text = { Text("Saved Places") },
                icon = { Icon(Icons.Rounded.Bookmark, contentDescription = null) }
            )
            Tab(
                selected = selectedTab == 1,
                onClick = { selectedTab = 1 },
                text = { Text("Favourite Routes") },
                icon = { Icon(Icons.Rounded.Route, contentDescription = null) }
            )
        }

        if (selectedTab == 0) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = searchFilter,
                        onValueChange = { searchFilter = it },
                        placeholder = { Text("Search saved places & notes…") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = { showNewFolderDialog = true }) {
                        Icon(Icons.Rounded.CreateNewFolder, contentDescription = "New folder")
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    (listOf("All") + state.folders).forEach { folder ->
                        FilterChip(
                            selected = selectedFolder == folder,
                            onClick = { selectedFolder = folder },
                            label = { Text(folder) }
                        )
                    }
                }
            }

            val displayedPlaces = remember(state.savedPlaces, selectedFolder, searchFilter) {
                state.savedPlaces.filter { p ->
                    (selectedFolder == "All" || p.folderName.equals(selectedFolder, ignoreCase = true)) &&
                        (searchFilter.isBlank() ||
                            p.name.contains(searchFilter, ignoreCase = true) ||
                            p.address.contains(searchFilter, ignoreCase = true) ||
                            p.notes.contains(searchFilter, ignoreCase = true))
                }
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (displayedPlaces.isEmpty()) {
                    item {
                        EmptyStateCard(
                            icon = Icons.Rounded.Bookmark,
                            title = "No Saved Places Yet",
                            subtitle = "Tap any point on the map or search for Home, Work, or favourite spots to store them offline in Room.",
                            action = {
                                Button(onClick = {
                                    viewModel.savePlace(
                                        name = "Pinned Spot",
                                        address = "Current Map Center",
                                        point = state.mapCenter,
                                        folderName = if (selectedFolder == "All") "General" else selectedFolder
                                    )
                                }) {
                                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Save Current Map Center")
                                }
                            }
                        )
                    }
                } else {
                    items(displayedPlaces, key = { it.id }) { place ->
                        Card(
                            shape = RoundedCornerShape(20.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = when (place.type) {
                                            SavedPlaceType.HOME -> Icons.Rounded.Home
                                            SavedPlaceType.WORK -> Icons.Rounded.Work
                                            else -> Icons.Rounded.Place
                                        },
                                        contentDescription = place.type.label,
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(place.name, style = MaterialTheme.typography.titleMedium)
                                        Text(
                                            text = "${place.folderName} • ${place.type.label}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                    IconButton(onClick = { editingPlace = place }) {
                                        Icon(Icons.Rounded.Edit, contentDescription = "Edit place")
                                    }
                                    IconButton(onClick = { viewModel.deleteSavedPlace(place.id) }) {
                                        Icon(Icons.Rounded.Delete, contentDescription = "Delete place")
                                    }
                                }
                                Text(
                                    text = place.address,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (place.notes.isNotBlank()) {
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(place.notes, style = MaterialTheme.typography.bodySmall)
                                }
                                Spacer(modifier = Modifier.height(10.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    FilledTonalButton(
                                        onClick = {
                                            viewModel.selectSearchResult(
                                                SearchResult(
                                                    id = "saved_${place.id}",
                                                    title = place.name,
                                                    subtitle = place.address,
                                                    fullAddress = place.address,
                                                    category = place.type.label,
                                                    point = GeoPointData(place.latitude, place.longitude)
                                                )
                                            )
                                        },
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text("Show on Map")
                                    }
                                    Button(
                                        onClick = {
                                            viewModel.startRouteToLocation(
                                                RouteWaypoint(place.name, GeoPointData(place.latitude, place.longitude))
                                            )
                                        },
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(Icons.Rounded.Directions, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Navigate")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        } else {
            val quickAccessRoutes = remember(state.savedRoutes) {
                state.savedRoutes.filter { it.pinnedQuickAccess || it.usageCount >= 2 }.take(6)
            }
            val displayedRoutes = remember(state.savedRoutes, routeSearchFilter) {
                if (routeSearchFilter.isBlank()) state.savedRoutes
                else state.savedRoutes.filter { r ->
                    r.name.contains(routeSearchFilter, ignoreCase = true) ||
                        r.originLabel.contains(routeSearchFilter, ignoreCase = true) ||
                        r.destinationLabel.contains(routeSearchFilter, ignoreCase = true)
                }
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = if (state.accountSession.isSignedIn) {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("routes_cloud_sync_banner")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = if (state.accountSession.isSignedIn) {
                                    Icons.Rounded.CloudDone
                                } else {
                                    Icons.Rounded.CloudOff
                                },
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (state.accountSession.isSignedIn) "Google Cloud Sync Active" else "Offline Room Storage",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = state.accountSession.syncStatusLabel,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (state.accountSession.isSignedIn) {
                                IconButton(
                                    onClick = viewModel::syncSavedRoutesNow,
                                    modifier = Modifier.testTag("sync_saved_routes_button")
                                ) {
                                    Icon(Icons.Rounded.Refresh, contentDescription = "Sync routes now")
                                }
                            } else {
                                TextButton(onClick = { viewModel.navigateToSection(AppSection.PROFILE) }) {
                                    Text("Sign In")
                                }
                            }
                        }
                    }
                }

                if (state.savedRoutes.isNotEmpty()) {
                    item {
                        OutlinedTextField(
                            value = routeSearchFilter,
                            onValueChange = { routeSearchFilter = it },
                            placeholder = { Text("Search saved routes…") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                if (quickAccessRoutes.isNotEmpty() && routeSearchFilter.isBlank()) {
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = "Quick Access (Pinned & Frequent)",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                quickAccessRoutes.forEach { quick ->
                                    FilledTonalButton(
                                        onClick = { viewModel.loadSavedRoute(quick) },
                                        modifier = Modifier.testTag("quick_route_${quick.id}")
                                    ) {
                                        Icon(
                                            imageVector = if (quick.pinnedQuickAccess) Icons.Rounded.PushPin else Icons.Rounded.Route,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = quick.name,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                if (displayedRoutes.isEmpty()) {
                    item {
                        EmptyStateCard(
                            icon = Icons.Rounded.Route,
                            title = if (state.savedRoutes.isEmpty()) "No Saved Routes" else "No Matching Routes",
                            subtitle = if (state.savedRoutes.isEmpty()) {
                                "Calculate a route in Navigate and tap Save to store it in Room (and auto-sync to Firestore when signed in)."
                            } else {
                                "Try a different route search filter."
                            },
                            action = {
                                Button(onClick = { viewModel.navigateToSection(AppSection.NAVIGATE) }) {
                                    Text("Plan a Route")
                                }
                            }
                        )
                    }
                } else {
                    items(displayedRoutes, key = { it.id }) { route ->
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
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Text(
                                                text = route.name,
                                                style = MaterialTheme.typography.titleMedium,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f, fill = false)
                                            )
                                            if (route.pinnedQuickAccess) {
                                                Surface(
                                                    shape = RoundedCornerShape(6.dp),
                                                    color = MaterialTheme.colorScheme.primaryContainer
                                                ) {
                                                    Text(
                                                        text = "Pinned",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.primary,
                                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                    )
                                                }
                                            }
                                        }
                                        Text(
                                            text = "${route.originLabel} → ${route.destinationLabel}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = buildString {
                                                append("${route.travelMode.label} • ${GeoMath.formatDistance(route.distanceMeters, state.settings.useImperialUnits)} • ${GeoMath.formatDuration(route.durationSeconds)}")
                                                if (route.usageCount > 0) append(" • Used ${route.usageCount}x")
                                                if (route.cloudDocId.isNotBlank()) append(" • Cloud")
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                    Row {
                                        IconButton(
                                            onClick = { viewModel.togglePinSavedRoute(route.id) },
                                            modifier = Modifier.testTag("pin_route_${route.id}")
                                        ) {
                                            Icon(
                                                imageVector = if (route.pinnedQuickAccess) Icons.Rounded.PushPin else Icons.Outlined.PushPin,
                                                contentDescription = if (route.pinnedQuickAccess) "Unpin quick access" else "Pin to quick access",
                                                tint = if (route.pinnedQuickAccess) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        IconButton(
                                            onClick = { renamingRoute = route },
                                            modifier = Modifier.testTag("rename_route_${route.id}")
                                        ) {
                                            Icon(Icons.Rounded.Edit, contentDescription = "Rename saved route")
                                        }
                                        IconButton(
                                            onClick = { viewModel.deleteSavedRoute(route.id) },
                                            modifier = Modifier.testTag("delete_route_${route.id}")
                                        ) {
                                            Icon(Icons.Rounded.Delete, contentDescription = "Delete saved route")
                                        }
                                    }
                                }
                                Spacer(modifier = Modifier.height(8.dp))
                                Button(
                                    onClick = { viewModel.loadSavedRoute(route) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("load_route_${route.id}")
                                ) {
                                    Icon(Icons.Rounded.Directions, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Load & Navigate")
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showNewFolderDialog) {
        var folderName by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showNewFolderDialog = false },
            title = { Text("Create Folder") },
            text = {
                OutlinedTextField(
                    value = folderName,
                    onValueChange = { folderName = it },
                    label = { Text("Folder name") },
                    singleLine = true
                )
            },
            confirmButton = {
                Button(onClick = {
                    viewModel.createFolder(folderName)
                    showNewFolderDialog = false
                }) { Text("Create") }
            },
            dismissButton = {
                TextButton(onClick = { showNewFolderDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (editingPlace != null) {
        val current = editingPlace!!
        var name by remember { mutableStateOf(current.name) }
        var folder by remember { mutableStateOf(current.folderName) }
        var notes by remember { mutableStateOf(current.notes) }
        AlertDialog(
            onDismissRequest = { editingPlace = null },
            title = { Text("Edit Saved Place") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Name") })
                    OutlinedTextField(value = folder, onValueChange = { folder = it }, label = { Text("Folder") })
                    OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("Notes") })
                }
            },
            confirmButton = {
                Button(onClick = {
                    viewModel.updateSavedPlace(current.copy(name = name, folderName = folder, notes = notes))
                    editingPlace = null
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { editingPlace = null }) { Text("Cancel") }
            }
        )
    }

    if (renamingRoute != null) {
        val currentRoute = renamingRoute!!
        var updatedName by remember { mutableStateOf(currentRoute.name) }
        AlertDialog(
            onDismissRequest = { renamingRoute = null },
            title = { Text("Rename Saved Route") },
            text = {
                OutlinedTextField(
                    value = updatedName,
                    onValueChange = { updatedName = it },
                    label = { Text("Route name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.renameSavedRoute(currentRoute.id, updatedName)
                        renamingRoute = null
                    },
                    enabled = updatedName.isNotBlank()
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { renamingRoute = null }) { Text("Cancel") }
            }
        )
    }
}
