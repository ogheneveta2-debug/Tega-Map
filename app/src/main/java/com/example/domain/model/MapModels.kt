package com.example.domain.model

import kotlinx.serialization.Serializable

@Serializable
data class GeoPointData(
    val latitude: Double,
    val longitude: Double
)

enum class AppSection(val label: String) {
    MAP("Map"),
    EXPLORE("Explore"),
    FRIENDS("Friends"),
    CHAT("Chat"),
    NAVIGATE("Navigate"),
    WEATHER("Weather"),
    SAVED("Saved"),
    TOOLS("Tools"),
    PROFILE("Connect"),
    SETTINGS("Settings")
}

enum class MapLayerType(
    val title: String,
    val subtitle: String,
    val supportsOfflineDownload: Boolean
) {
    STANDARD(
        title = "Standard Street",
        subtitle = "OpenStreetMap Carto",
        supportsOfflineDownload = false // Respect OSM public tile server bulk download policy
    ),
    SATELLITE(
        title = "Satellite Imagery",
        subtitle = "Esri World Imagery",
        supportsOfflineDownload = false
    ),
    TERRAIN(
        title = "Terrain & Topo",
        subtitle = "OpenTopoMap Contours & Shading",
        supportsOfflineDownload = true
    ),
    DARK(
        title = "Dark Night",
        subtitle = "CartoDB Dark Matter",
        supportsOfflineDownload = true
    ),
    LIGHT_MINIMAL(
        title = "Minimal Light",
        subtitle = "CartoDB Positron",
        supportsOfflineDownload = true
    )
}

enum class WeatherOverlayType(val title: String) {
    NONE("Off"),
    OPEN_METEO_LIVE("Open-Meteo Live"),
    RAIN_RADAR("Rain Radar"),
    PRECIP_CLOUD("Clouds & Precip")
}

enum class SearchCategoryFilter(val label: String) {
    ALL("All"),
    CITIES("Cities & Towns"),
    STREETS("Streets & Addresses"),
    LANDMARKS("Landmarks & Nature"),
    FACILITIES("Public & Business")
}

data class SearchResult(
    val id: String,
    val title: String,
    val subtitle: String,
    val fullAddress: String,
    val category: String,
    val point: GeoPointData,
    val importance: Double = 0.0,
    val boundingBox: List<Double>? = null
)

enum class PoiCategory(
    val label: String,
    val overpassFilter: String
) {
    RESTAURANT("Restaurants", "[\"amenity\"=\"restaurant\"]"),
    HOTEL("Hotels", "[\"tourism\"~\"hotel|guest_house|hostel\"]"),
    HOSPITAL("Hospitals", "[\"amenity\"~\"hospital|clinic\"]"),
    PHARMACY("Pharmacies", "[\"amenity\"=\"pharmacy\"]"),
    SHOPPING_CENTRE("Shopping Centres", "[\"shop\"~\"mall|department_store\"]"),
    SUPERMARKET("Supermarkets", "[\"shop\"=\"supermarket\"]"),
    FUEL_STATION("Fuel Stations", "[\"amenity\"=\"fuel\"]"),
    AIRPORT("Airports", "[\"aeroway\"=\"aerodrome\"]"),
    SCHOOL("Schools", "[\"amenity\"~\"school|university|college\"]"),
    BANK("Banks", "[\"amenity\"=\"bank\"]"),
    ATM("ATMs", "[\"amenity\"=\"atm\"]"),
    PARK("Parks", "[\"leisure\"=\"park\"]"),
    TOURIST_ATTRACTION("Attractions", "[\"tourism\"~\"attraction|museum|viewpoint|monument\"]"),
    TRANSPORT_STATION("Transit Stations", "[\"public_transport\"~\"station|stop_position\"][\"railway\"~\"station|subway_entrance|tram_stop\"]"),
    GOVERNMENT("Government", "[\"amenity\"~\"townhall|courthouse|police|post_office\"]"),
    ENTERTAINMENT("Entertainment", "[\"amenity\"~\"cinema|theatre|arts_centre|nightclub\"]")
}

data class PoiPlace(
    val id: Long,
    val name: String,
    val category: PoiCategory,
    val point: GeoPointData,
    val address: String,
    val phone: String? = null,
    val website: String? = null,
    val openingHours: String? = null,
    val distanceMeters: Double = 0.0
)

enum class TransportFeatureType(val label: String) {
    TRANSIT_STATION("Public Transport"),
    ROAD_CONSTRUCTION("Road Works / Closure"),
    ROAD_RESTRICTION("Access / Barrier")
}

data class TransportFeature(
    val id: Long,
    val name: String,
    val type: TransportFeatureType,
    val description: String,
    val point: GeoPointData,
    val distanceMeters: Double
)

enum class TravelMode(
    val label: String,
    val osrmProfile: String
) {
    DRIVING("Driving", "driving"),
    WALKING("Walking", "foot"),
    CYCLING("Cycling", "bicycle")
}

enum class RoutePreference(
    val label: String,
    val subtitle: String
) {
    FASTEST("Fastest", "Shortest travel time"),
    SHORTEST("Shortest", "Minimal distance"),
    ECO_FRIENDLY("Eco-Friendly", "Lowest climb & energy")
}

data class RouteWaypoint(
    val label: String,
    val point: GeoPointData
)

data class RouteStep(
    val instruction: String,
    val streetName: String,
    val distanceMeters: Double,
    val durationSeconds: Double,
    val maneuverType: String,
    val maneuverModifier: String?,
    val location: GeoPointData
)

data class RouteOption(
    val id: String,
    val summary: String,
    val mode: TravelMode,
    val distanceMeters: Double,
    val durationSeconds: Double,
    val geometry: List<GeoPointData>,
    val steps: List<RouteStep>,
    val waypoints: List<RouteWaypoint>,
    val preferenceTag: RoutePreference = RoutePreference.FASTEST,
    val elevationGainMeters: Double = 0.0,
    val elevationLossMeters: Double = 0.0,
    val elevationProfileMeters: List<Double> = emptyList(),
    val ecoScoreLabel: String = ""
)

enum class SavedPlaceType(val label: String) {
    HOME("Home"),
    WORK("Work"),
    FAVOURITE("Favourite"),
    FREQUENT("Frequent"),
    CUSTOM("Custom")
}

data class SavedPlace(
    val id: Long = 0L,
    val name: String,
    val address: String,
    val notes: String = "",
    val folderName: String = "General",
    val type: SavedPlaceType = SavedPlaceType.FAVOURITE,
    val latitude: Double,
    val longitude: Double,
    val elevationMeters: Double? = null,
    val createdAt: Long = System.currentTimeMillis()
)

data class SavedRoute(
    val id: Long = 0L,
    val name: String,
    val originLabel: String,
    val destinationLabel: String,
    val originLat: Double,
    val originLng: Double,
    val destLat: Double,
    val destLng: Double,
    val travelMode: TravelMode,
    val distanceMeters: Double,
    val durationSeconds: Double,
    val geometryJson: String,
    val createdAt: Long = System.currentTimeMillis(),
    val pinnedQuickAccess: Boolean = false,
    val usageCount: Int = 0,
    val lastUsedAt: Long = createdAt,
    val cloudDocId: String = ""
)

data class CustomPin(
    val id: Long = 0L,
    val title: String,
    val note: String = "",
    val latitude: Double,
    val longitude: Double,
    val colorHex: String = "#007B83",
    val createdAt: Long = System.currentTimeMillis()
)

data class OfflineArea(
    val id: Long = 0L,
    val name: String,
    val layerType: MapLayerType,
    val north: Double,
    val south: Double,
    val east: Double,
    val west: Double,
    val minZoom: Int,
    val maxZoom: Int,
    val tileCount: Int,
    val sizeBytes: Long,
    val createdAt: Long = System.currentTimeMillis()
)

enum class ToolMode(val label: String) {
    NONE("Browse"),
    MEASURE_DISTANCE("Distance"),
    MEASURE_AREA("Area"),
    PICK_COORDINATE("Coordinates"),
    ADD_PIN("Add Pin")
}

enum class CommunityIncidentType(
    val label: String,
    val description: String,
    val colorHex: String
) {
    TRAFFIC_JAM("Heavy Traffic", "Slow or stationary traffic", "#EA580C"),
    ACCIDENT("Accident", "Vehicle crash or disabled vehicle", "#DC2626"),
    ROAD_CLOSURE("Road Closure", "Road blocked or closed off", "#991B1B"),
    HAZARD("Hazard / Pothole", "Pothole, debris or road obstruction", "#D97706"),
    FLOOD("Flooded Road", "Waterlogged or flooded road", "#2563EB"),
    POLICE_CHECK("Police / Speed Radar", "Speed check or checkpoint", "#7C3AED"),
    CONSTRUCTION("Construction", "Road work or lane restriction", "#CA8A04")
}

data class CommunityReport(
    val id: String,
    val reporterName: String,
    val incidentType: CommunityIncidentType,
    val note: String,
    val latitude: Double,
    val longitude: Double,
    val timestampEpochMs: Long = System.currentTimeMillis(),
    val confirmCount: Int = 1
) {
    fun minutesAgo(nowMs: Long = System.currentTimeMillis()): Int {
        val diff = (nowMs - timestampEpochMs).coerceAtLeast(0L)
        return (diff / 60_000L).toInt()
    }
    fun isExpired(nowMs: Long = System.currentTimeMillis()): Boolean {
        return (nowMs - timestampEpochMs) > 4L * 60L * 60_000L
    }
}

data class NavigationLiveState(
    val isActive: Boolean = false,
    val autoFollow: Boolean = true,
    val isMinimized: Boolean = false,
    val currentStepIndex: Int = 0,
    val remainingDistanceMeters: Double = 0.0,
    val remainingDurationSeconds: Double = 0.0,
    val distanceToNextManeuverMeters: Double = 0.0,
    val currentSpeedMps: Float = 0f,
    val headingDegrees: Float = 0f,
    val isOffRoute: Boolean = false,
    val isRecalculating: Boolean = false,
    val progressFraction: Float = 0f,
    val destinationLabel: String = "",
    val nextStreetName: String = "",
    val lastVoiceAlert: String? = null
)

data class SelectedLocationDetails(
    val title: String,
    val subtitle: String,
    val point: GeoPointData,
    val elevationMeters: Double? = null,
    val isLoadingDetails: Boolean = false
)
