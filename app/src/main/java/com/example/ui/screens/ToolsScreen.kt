package com.example.ui.screens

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
import androidx.compose.material.icons.rounded.AddLocationAlt
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.FlightTakeoff
import androidx.compose.material.icons.rounded.GpsFixed
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.SquareFoot
import androidx.compose.material.icons.rounded.Straighten
import androidx.compose.material.icons.rounded.Terrain
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.domain.model.AppSection
import com.example.domain.model.CustomPin
import com.example.domain.model.GeoMath
import com.example.domain.model.MapLayerType
import com.example.domain.model.ToolMode
import com.example.ui.components.SectionHeader
import com.example.ui.viewmodel.TegasMapUiState
import com.example.ui.viewmodel.TegasMapViewModel
import java.util.Locale

@Composable
fun ToolsScreen(
    state: TegasMapUiState,
    viewModel: TegasMapViewModel,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var coordInput by remember {
        mutableStateOf(
            String.format(Locale.US, "%.5f, %.5f", state.mapCenter.latitude, state.mapCenter.longitude)
        )
    }
    var offlineName by remember { mutableStateOf("Local Area") }
    var offlineLayer by remember { mutableStateOf(MapLayerType.TERRAIN) }
    var editingPin by remember { mutableStateOf<CustomPin?>(null) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            SectionHeader(
                title = "Cartographic Toolbox",
                subtitle = "Geodesic measurement, coordinates, pin management, elevation & offline areas"
            )
        }

        // 0. 3D Globe & Earth Landmark Explorer
        item {
            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)),
                elevation = CardDefaults.cardElevation(2.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Public, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "3D Globe & Earth Landmark Explorer",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Text(
                        text = "Fly directly to famous global landmarks and wonders with 1-tap camera navigation:",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val landmarks = listOf(
                            Triple("Everest", 27.9881, 86.9250),
                            Triple("Eiffel Tower", 48.8584, 2.2945),
                            Triple("Grand Canyon", 36.1069, -112.1129),
                            Triple("Pyramids", 29.9792, 31.1342),
                            Triple("Tokyo Skytree", 35.7100, 139.8107),
                            Triple("Burj Khalifa", 25.1972, 55.2744),
                            Triple("Statue of Liberty", 40.6892, -74.0445)
                        )
                        landmarks.forEach { (name, lat, lon) ->
                            FilledTonalButton(
                                onClick = {
                                    viewModel.jumpToCoordinates(lat, lon)
                                    viewModel.showStatus("Flying to $name...")
                                    viewModel.navigateToSection(AppSection.MAP)
                                },
                                modifier = Modifier.testTag("landmark_${name.lowercase().replace(' ', '_')}")
                            ) {
                                Icon(Icons.Rounded.FlightTakeoff, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(name)
                            }
                        }
                    }
                }
            }
        }

        // 1. Distance & Area Measurement
        item {
            Card(shape = RoundedCornerShape(22.dp), elevation = CardDefaults.cardElevation(2.dp)) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.SquareFoot, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Distance & Area Measurement", style = MaterialTheme.typography.titleMedium)
                    }
                    Text(
                        text = "Last measured: ${GeoMath.formatDistance(state.measuredDistanceMeters, state.settings.useImperialUnits)} • Area: ${GeoMath.formatArea(state.measuredAreaSqMeters, state.settings.useImperialUnits)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                viewModel.clearMeasurePoints()
                                viewModel.setToolMode(ToolMode.MEASURE_DISTANCE)
                                viewModel.navigateToSection(AppSection.MAP)
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("tool_measure_distance")
                        ) {
                            Icon(Icons.Rounded.Straighten, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Distance")
                        }
                        FilledTonalButton(
                            onClick = {
                                viewModel.clearMeasurePoints()
                                viewModel.setToolMode(ToolMode.MEASURE_AREA)
                                viewModel.navigateToSection(AppSection.MAP)
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("tool_measure_area")
                        ) {
                            Icon(Icons.Rounded.Explore, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Area Polygon")
                        }
                    }
                }
            }
        }

        // 2. Coordinate Tools, Elevation & Location Sharing
        item {
            Card(shape = RoundedCornerShape(22.dp), elevation = CardDefaults.cardElevation(2.dp)) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.GpsFixed, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Coordinates & Elevation", style = MaterialTheme.typography.titleMedium)
                    }
                    Text(
                        text = "Map Center DD: ${String.format(Locale.US, "%.5f, %.5f", state.mapCenter.latitude, state.mapCenter.longitude)}",
                        style = MaterialTheme.typography.labelSmall
                    )
                    Text(
                        text = "DMS: ${GeoMath.formatDms(state.mapCenter.latitude, state.mapCenter.longitude)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    state.toolElevationMeters?.let { elev ->
                        val label = if (state.settings.useImperialUnits) "${(elev * 3.28084).toInt()} ft" else "${elev.toInt()} m"
                        Text("Elevation: $label (Open-Meteo DEM)", style = MaterialTheme.typography.bodySmall)
                    }
                    OutlinedTextField(
                        value = coordInput,
                        onValueChange = { coordInput = it },
                        label = { Text("Go to coordinates (lat, lng)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                val parsed = GeoMath.parseCoordinateInput(coordInput)
                                if (parsed != null) {
                                    viewModel.jumpToCoordinates(parsed.latitude, parsed.longitude)
                                } else {
                                    viewModel.showStatus("Enter valid coordinates like 6.5244, 3.3792")
                                }
                            },
                            modifier = Modifier.weight(1f)
                        ) { Text("Jump") }
                        FilledTonalButton(
                            onClick = { viewModel.lookupElevationForTool(state.mapCenter) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.Terrain, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Elevation")
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = {
                                val dd = String.format(Locale.US, "%.5f, %.5f", state.mapCenter.latitude, state.mapCenter.longitude)
                                clipboard.setText(AnnotatedString(dd))
                                viewModel.showStatus("Copied $dd")
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Copy")
                        }
                        OutlinedButton(
                            onClick = { shareCoordinates(context, "Map Location", state.mapCenter) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Share")
                        }
                    }
                }
            }
        }

        // 3. Pin Management (add, drag on map, rename, delete)
        item {
            Card(shape = RoundedCornerShape(22.dp), elevation = CardDefaults.cardElevation(2.dp)) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.AddLocationAlt, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Pin Manager (${state.customPins.size})", style = MaterialTheme.typography.titleMedium)
                        }
                        Button(
                            onClick = {
                                viewModel.setToolMode(ToolMode.ADD_PIN)
                                viewModel.navigateToSection(AppSection.MAP)
                            },
                            modifier = Modifier.testTag("tool_drop_pin")
                        ) { Text("Drop on Map") }
                    }
                    Text(
                        text = "Tip: Drag any custom pin on the main map to reposition it.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    state.customPins.forEach { pin ->
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(pin.title, style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        text = String.format(Locale.US, "%.4f, %.4f", pin.latitude, pin.longitude),
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                }
                                IconButton(onClick = { viewModel.jumpToCoordinates(pin.latitude, pin.longitude) }) {
                                    Icon(Icons.Rounded.Explore, contentDescription = "Locate pin")
                                }
                                IconButton(onClick = { editingPin = pin }) {
                                    Icon(Icons.Rounded.Edit, contentDescription = "Rename pin")
                                }
                                IconButton(onClick = { viewModel.deleteCustomPin(pin.id) }) {
                                    Icon(Icons.Rounded.Delete, contentDescription = "Delete pin")
                                }
                            }
                        }
                    }
                }
            }
        }

        // 4. Offline Map Capabilities
        item {
            Card(shape = RoundedCornerShape(22.dp), elevation = CardDefaults.cardElevation(2.dp)) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.CloudDownload, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Offline Map Areas", style = MaterialTheme.typography.titleMedium)
                    }
                    Text(
                        text = "Bounded offline downloads are enabled for Terrain & CARTO styles (respecting OSM public tile server limits). Cached tile storage: ${String.format(Locale.US, "%.2f MB", state.tileCacheBytes / (1024.0 * 1024.0))}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = offlineName,
                        onValueChange = { offlineName = it },
                        label = { Text("Area name (around current map center)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(MapLayerType.TERRAIN, MapLayerType.DARK, MapLayerType.LIGHT_MINIMAL).forEach { layer ->
                            FilterChip(
                                selected = offlineLayer == layer,
                                onClick = { offlineLayer = layer },
                                label = { Text(layer.title) }
                            )
                        }
                    }

                    if (state.offlineDownloadProgress.isDownloading) {
                        val p = state.offlineDownloadProgress
                        LinearProgressIndicator(
                            progress = { p.doneTiles.toFloat() / p.totalTiles.coerceAtLeast(1) },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Text(
                            text = "Downloading ${p.areaName}: ${p.doneTiles}/${p.totalTiles} tiles",
                            style = MaterialTheme.typography.labelSmall
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { viewModel.downloadCurrentMapArea(offlineName, offlineLayer) },
                            enabled = !state.offlineDownloadProgress.isDownloading,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("download_offline_area_button")
                        ) { Text("Download Area") }
                        OutlinedButton(
                            onClick = viewModel::clearOfflineTileCache,
                            modifier = Modifier.weight(1f)
                        ) { Text("Clear Cache") }
                    }
                }
            }
        }

        items(state.offlineAreas, key = { it.id }) { area ->
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 1.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(area.name, style = MaterialTheme.typography.titleSmall)
                        Text(
                            text = "${area.layerType.title} • ${area.tileCount} tiles • ${String.format(Locale.US, "%.2f MB", area.sizeBytes / (1024.0 * 1024.0))}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = { viewModel.deleteOfflineArea(area.id) }) {
                        Icon(Icons.Rounded.Delete, contentDescription = "Delete offline area")
                    }
                }
            }
        }
    }

    if (editingPin != null) {
        val current = editingPin!!
        var title by remember { mutableStateOf(current.title) }
        var note by remember { mutableStateOf(current.note) }
        AlertDialog(
            onDismissRequest = { editingPin = null },
            title = { Text("Edit Pin") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Title") })
                    OutlinedTextField(value = note, onValueChange = { note = it }, label = { Text("Note") })
                }
            },
            confirmButton = {
                Button(onClick = {
                    viewModel.updateCustomPin(current.copy(title = title, note = note))
                    editingPin = null
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { editingPin = null }) { Text("Cancel") }
            }
        )
    }
}
