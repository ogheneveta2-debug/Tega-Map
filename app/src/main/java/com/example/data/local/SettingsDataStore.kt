package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.domain.model.MapLayerType
import com.example.domain.model.TravelMode
import com.example.ui.theme.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "tegas_map_settings")

data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val defaultMapLayer: MapLayerType = MapLayerType.STANDARD,
    val defaultTravelMode: TravelMode = TravelMode.DRIVING,
    val voiceGuidanceEnabled: Boolean = true,
    val useImperialUnits: Boolean = false,
    val useFahrenheit: Boolean = false,
    val mapRotationEnabled: Boolean = true,
    val autoFollowGps: Boolean = true,
    val showCompass: Boolean = true,
    val showScaleBar: Boolean = true,
    val weatherNotificationsEnabled: Boolean = false,
    val rainAlertsEnabled: Boolean = true,
    val saveSearchHistory: Boolean = true,
    val saveLocationHistory: Boolean = true
)

class SettingsDataStore(private val context: Context) {

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val DEFAULT_LAYER = stringPreferencesKey("default_layer")
        val DEFAULT_TRAVEL_MODE = stringPreferencesKey("default_travel_mode")
        val VOICE_GUIDANCE = booleanPreferencesKey("voice_guidance")
        val IMPERIAL_UNITS = booleanPreferencesKey("imperial_units")
        val FAHRENHEIT = booleanPreferencesKey("fahrenheit")
        val MAP_ROTATION = booleanPreferencesKey("map_rotation")
        val AUTO_FOLLOW_GPS = booleanPreferencesKey("auto_follow_gps")
        val SHOW_COMPASS = booleanPreferencesKey("show_compass")
        val SHOW_SCALE_BAR = booleanPreferencesKey("show_scale_bar")
        val WEATHER_NOTIFS = booleanPreferencesKey("weather_notifs")
        val RAIN_ALERTS = booleanPreferencesKey("rain_alerts")
        val SAVE_SEARCH_HISTORY = booleanPreferencesKey("save_search_history")
        val SAVE_LOCATION_HISTORY = booleanPreferencesKey("save_location_history")
    }

    val settingsFlow: Flow<AppSettings> = context.dataStore.data.map { prefs ->
        AppSettings(
            themeMode = prefs[Keys.THEME_MODE]?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() }
                ?: ThemeMode.SYSTEM,
            defaultMapLayer = prefs[Keys.DEFAULT_LAYER]?.let { runCatching { MapLayerType.valueOf(it) }.getOrNull() }
                ?: MapLayerType.STANDARD,
            defaultTravelMode = prefs[Keys.DEFAULT_TRAVEL_MODE]?.let { runCatching { TravelMode.valueOf(it) }.getOrNull() }
                ?: TravelMode.DRIVING,
            voiceGuidanceEnabled = prefs[Keys.VOICE_GUIDANCE] ?: true,
            useImperialUnits = prefs[Keys.IMPERIAL_UNITS] ?: false,
            useFahrenheit = prefs[Keys.FAHRENHEIT] ?: false,
            mapRotationEnabled = prefs[Keys.MAP_ROTATION] ?: true,
            autoFollowGps = prefs[Keys.AUTO_FOLLOW_GPS] ?: true,
            showCompass = prefs[Keys.SHOW_COMPASS] ?: true,
            showScaleBar = prefs[Keys.SHOW_SCALE_BAR] ?: true,
            weatherNotificationsEnabled = prefs[Keys.WEATHER_NOTIFS] ?: false,
            rainAlertsEnabled = prefs[Keys.RAIN_ALERTS] ?: true,
            saveSearchHistory = prefs[Keys.SAVE_SEARCH_HISTORY] ?: true,
            saveLocationHistory = prefs[Keys.SAVE_LOCATION_HISTORY] ?: true
        )
    }

    suspend fun setThemeMode(mode: ThemeMode) = update { it[Keys.THEME_MODE] = mode.name }
    suspend fun setDefaultMapLayer(layer: MapLayerType) = update { it[Keys.DEFAULT_LAYER] = layer.name }
    suspend fun setDefaultTravelMode(mode: TravelMode) = update { it[Keys.DEFAULT_TRAVEL_MODE] = mode.name }
    suspend fun setVoiceGuidance(enabled: Boolean) = update { it[Keys.VOICE_GUIDANCE] = enabled }
    suspend fun setImperialUnits(enabled: Boolean) = update { it[Keys.IMPERIAL_UNITS] = enabled }
    suspend fun setFahrenheit(enabled: Boolean) = update { it[Keys.FAHRENHEIT] = enabled }
    suspend fun setMapRotation(enabled: Boolean) = update { it[Keys.MAP_ROTATION] = enabled }
    suspend fun setAutoFollowGps(enabled: Boolean) = update { it[Keys.AUTO_FOLLOW_GPS] = enabled }
    suspend fun setShowCompass(enabled: Boolean) = update { it[Keys.SHOW_COMPASS] = enabled }
    suspend fun setShowScaleBar(enabled: Boolean) = update { it[Keys.SHOW_SCALE_BAR] = enabled }
    suspend fun setWeatherNotifications(enabled: Boolean) = update { it[Keys.WEATHER_NOTIFS] = enabled }
    suspend fun setRainAlerts(enabled: Boolean) = update { it[Keys.RAIN_ALERTS] = enabled }
    suspend fun setSaveSearchHistory(enabled: Boolean) = update { it[Keys.SAVE_SEARCH_HISTORY] = enabled }
    suspend fun setSaveLocationHistory(enabled: Boolean) = update { it[Keys.SAVE_LOCATION_HISTORY] = enabled }

    private suspend fun update(block: (androidx.datastore.preferences.core.MutablePreferences) -> Unit) {
        context.dataStore.edit { block(it) }
    }
}
