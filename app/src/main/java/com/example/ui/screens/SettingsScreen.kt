package com.example.ui.screens

import android.Manifest
import android.os.Build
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import com.example.domain.model.MapLayerType
import com.example.domain.model.TravelMode
import com.example.ui.components.SectionHeader
import com.example.ui.theme.ThemeMode
import com.example.ui.viewmodel.TegasMapUiState
import com.example.ui.viewmodel.TegasMapViewModel

@Composable
fun SettingsScreen(
    state: TegasMapUiState,
    viewModel: TegasMapViewModel,
    onRequestLocationPermission: () -> Unit,
    modifier: Modifier = Modifier
) {
    val settings = state.settings
    var showClearConfirm by remember { mutableStateOf(false) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        viewModel.setWeatherNotifications(granted)
        if (!granted) {
            viewModel.showStatus("Notification permission denied. Weather alerts remain disabled.")
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            SectionHeader(
                title = "Settings",
                subtitle = "Appearance, Navigation, Weather, Map, Privacy & Account Architecture"
            )
        }

        // Appearance
        item {
            SettingsSectionCard(title = "Appearance") {
                Text("Theme", style = MaterialTheme.typography.labelLarge)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ThemeMode.entries.forEach { mode ->
                        FilterChip(
                            selected = settings.themeMode == mode,
                            onClick = { viewModel.setThemeMode(mode) },
                            label = { Text(mode.label) },
                            modifier = Modifier.testTag("theme_${mode.name}")
                        )
                    }
                }
            }
        }

        // Navigation
        item {
            SettingsSectionCard(title = "Navigation") {
                Text("Default Travel Mode", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TravelMode.entries.forEach { mode ->
                        FilterChip(
                            selected = settings.defaultTravelMode == mode,
                            onClick = { viewModel.setDefaultTravelMode(mode) },
                            label = { Text(mode.label) }
                        )
                    }
                }
                SettingsToggleRow(
                    title = "Voice Guidance (Text-to-Speech)",
                    subtitle = "Speak turn-by-turn maneuvers during live navigation",
                    checked = settings.voiceGuidanceEnabled,
                    onCheckedChange = viewModel::setVoiceGuidance
                )
                SettingsToggleRow(
                    title = "Imperial Distance Units (mi / ft)",
                    subtitle = "Switch between metric (km/m) and imperial (mi/ft)",
                    checked = settings.useImperialUnits,
                    onCheckedChange = viewModel::setImperialUnits
                )
            }
        }

        // Weather
        item {
            SettingsSectionCard(title = "Weather & Notifications") {
                SettingsToggleRow(
                    title = "Use Fahrenheit (°F)",
                    subtitle = "Display temperatures in Fahrenheit instead of Celsius",
                    checked = settings.useFahrenheit,
                    onCheckedChange = viewModel::setFahrenheit
                )
                SettingsToggleRow(
                    title = "Weather & Rain Notifications",
                    subtitle = "Permission-based alerts for severe conditions or rain",
                    checked = settings.weatherNotificationsEnabled,
                    onCheckedChange = { enabled ->
                        if (enabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        } else {
                            viewModel.setWeatherNotifications(enabled)
                        }
                    }
                )
                SettingsToggleRow(
                    title = "Rain & Storm Advisories",
                    subtitle = "Notify when high rain probability or severe WMO codes appear",
                    checked = settings.rainAlertsEnabled,
                    onCheckedChange = viewModel::setRainAlerts
                )
            }
        }

        // Map
        item {
            SettingsSectionCard(title = "Map Controls & Defaults") {
                Text("Default Map Layer", style = MaterialTheme.typography.labelLarge)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    MapLayerType.entries.forEach { layer ->
                        FilterChip(
                            selected = settings.defaultMapLayer == layer,
                            onClick = { viewModel.setDefaultMapLayer(layer) },
                            label = { Text(layer.title) }
                        )
                    }
                }
                SettingsToggleRow(
                    title = "Two-Finger Map Rotation",
                    subtitle = "Allow rotating map orientation with gestures",
                    checked = settings.mapRotationEnabled,
                    onCheckedChange = viewModel::setMapRotation
                )
                SettingsToggleRow(
                    title = "Auto-Follow GPS During Navigation",
                    subtitle = "Automatically center camera on active GPS fixes",
                    checked = settings.autoFollowGps,
                    onCheckedChange = viewModel::setAutoFollowGps
                )
                SettingsToggleRow(
                    title = "Show Compass Indicator",
                    subtitle = "Display live magnetic heading pill on map",
                    checked = settings.showCompass,
                    onCheckedChange = viewModel::setShowCompass
                )
                SettingsToggleRow(
                    title = "Show Map Scale Bar",
                    subtitle = "Display dynamic distance scale bar overlay",
                    checked = settings.showScaleBar,
                    onCheckedChange = viewModel::setShowScaleBar
                )
            }
        }

        // Privacy & Data Management
        item {
            SettingsSectionCard(title = "Privacy & Data") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("GPS Location Permission", style = MaterialTheme.typography.bodyLarge)
                        Text(
                            text = if (state.hasLocationPermission) "Granted" else "Not granted — tap to allow",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (!state.hasLocationPermission) {
                        OutlinedButton(onClick = onRequestLocationPermission) { Text("Grant") }
                    }
                }
                SettingsToggleRow(
                    title = "Save Search History",
                    subtitle = "Keep recent searches locally for faster suggestions",
                    checked = settings.saveSearchHistory,
                    onCheckedChange = viewModel::setSaveSearchHistory
                )
                SettingsToggleRow(
                    title = "Track Local Session Location",
                    subtitle = "Allow GPS updates while app is open",
                    checked = settings.saveLocationHistory,
                    onCheckedChange = viewModel::setSaveLocationHistory
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = viewModel::clearSearchHistory,
                        modifier = Modifier.weight(1f)
                    ) { Text("Clear History") }
                    OutlinedButton(
                        onClick = viewModel::clearOfflineTileCache,
                        modifier = Modifier.weight(1f)
                    ) { Text("Clear Tile Cache") }
                }
                Button(
                    onClick = { showClearConfirm = true },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Clear All Saved Data")
                }
            }
        }

        // Tega's Connect Account & Sync
        item {
            val authUser = com.google.firebase.auth.FirebaseAuth.getInstance().currentUser
            SettingsSectionCard(title = "Tega's Connect Account") {
                Text(
                    text = if (authUser != null) {
                        "Signed in as ${authUser.displayName ?: "Explorer"} (${authUser.email ?: "Google Account"})"
                    } else {
                        "Local-first mode active — Sign in to unlock Tega's Connect"
                    },
                    style = MaterialTheme.typography.bodyMedium
                )
                Text(
                    text = "Maps, search, weather, and saved places remain available offline in Room & DataStore. Tega's Connect adds friends, voluntary live location sharing, Tega's Chat, and voice/video calling via Firebase.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedButton(
                    onClick = { viewModel.navigateToSection(com.example.domain.model.AppSection.PROFILE) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(if (authUser != null) "Manage Tega's Connect Profile" else "Sign in with Google")
                }
            }
        }

        item {
            val clipboard = LocalClipboardManager.current
            SettingsSectionCard(title = "APK Download & Installation") {
                Text(
                    text = "Direct compiled APK is ready at:\napp/build/outputs/apk/debug/app-debug.apk\n\nYou can sideload this APK directly to any Android device or export your project from the AI Studio settings menu.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedButton(
                    onClick = {
                        clipboard.setText(AnnotatedString("https://ais-dev-xmqipinxzs7rkx733fcp2h-927540926684.europe-west2.run.app"))
                        viewModel.showStatus("Copied web app URL to clipboard!")
                    },
                    modifier = Modifier.fillMaxWidth().testTag("copy_apk_url_button")
                ) {
                    Text("Copy Web App URL")
                }
            }
        }

        item {
            SettingsSectionCard(title = "About Tega's Map") {
                Text("Tega's Map • Version 1.0.0", style = MaterialTheme.typography.titleSmall)
                Text(
                    text = "Map Data: © OpenStreetMap contributors, CARTO, Esri, OpenTopoMap\nGeocoding & Discovery: Nominatim & Overpass API\nRouting: OSRM\nWeather & Elevation: Open-Meteo & RainViewer",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }

    if (showClearConfirm) {
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            title = { Text("Clear All Data?") },
            text = { Text("This will delete all saved places, routes, custom pins, search history, and offline tile caches.") },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.clearAllStoredData()
                        showClearConfirm = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) { Text("Clear Everything") }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirm = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun SettingsSectionCard(
    title: String,
    content: @Composable () -> Unit
) {
    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
            HorizontalDivider()
            content()
        }
    }
}

@Composable
private fun SettingsToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
