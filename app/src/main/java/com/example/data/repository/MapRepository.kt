package com.example.data.repository

import android.util.LruCache
import com.example.data.local.CachedWeatherEntity
import com.example.data.local.CustomPinEntity
import com.example.data.local.FolderEntity
import com.example.data.local.OfflineAreaEntity
import com.example.data.local.SavedPlaceEntity
import com.example.data.local.SavedRouteEntity
import com.example.data.local.SearchHistoryEntity
import com.example.data.local.TegasDatabase
import com.example.data.remote.CloudSavedRouteDto
import com.example.data.remote.NetworkClient
import com.example.data.remote.NominatimPlaceDto
import com.example.data.remote.OpenMeteoForecastDto
import com.example.data.remote.OsrmStepDto
import com.example.data.remote.SavedRoutesCloudRepository
import com.example.domain.model.CustomPin
import com.example.domain.model.DailyForecast
import com.example.domain.model.GeoMath
import com.example.domain.model.GeoPointData
import com.example.domain.model.HourlyForecast
import com.example.domain.model.MapLayerType
import com.example.domain.model.OfflineArea
import com.example.domain.model.PoiCategory
import com.example.domain.model.PoiPlace
import com.example.domain.model.RouteOption
import com.example.domain.model.RoutePreference
import com.example.domain.model.RouteStep
import com.example.domain.model.RouteWaypoint
import com.example.domain.model.RouteWeatherReport
import com.example.domain.model.SavedPlace
import com.example.domain.model.SavedPlaceType
import com.example.domain.model.SavedRoute
import com.example.domain.model.SearchCategoryFilter
import com.example.domain.model.SearchResult
import com.example.domain.model.TransportFeature
import com.example.domain.model.TransportFeatureType
import com.example.domain.model.TravelMode
import com.example.domain.model.WeatherReport
import com.example.domain.model.WmoCodeMapper
import com.example.services.RouteWeatherAndElevationAnalyzer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Locale

class MapRepository(
    private val database: TegasDatabase,
    private val cloudSavedRoutes: SavedRoutesCloudRepository? = null
) {

    private val nominatim = NetworkClient.nominatimApi
    private val overpass = NetworkClient.overpassApi
    private val osrm = NetworkClient.osrmApi
    private val openMeteo = NetworkClient.openMeteoApi
    private val rainViewer = NetworkClient.rainViewerApi
    private val moshi = NetworkClient.moshi

    private val searchCache = LruCache<String, List<SearchResult>>(40)

    // --- Saved Data Flows ---
    val savedPlacesFlow: Flow<List<SavedPlace>> = database.savedPlaceDao().observeAll().map { list ->
        list.map {
            SavedPlace(
                id = it.id,
                name = it.name,
                address = it.address,
                notes = it.notes,
                folderName = it.folderName,
                type = runCatching { SavedPlaceType.valueOf(it.typeName) }.getOrDefault(SavedPlaceType.FAVOURITE),
                latitude = it.latitude,
                longitude = it.longitude,
                elevationMeters = it.elevationMeters,
                createdAt = it.createdAt
            )
        }
    }

    val foldersFlow: Flow<List<String>> = database.folderDao().observeAll().map { list ->
        (listOf("General", "Travel", "Work & Commute") + list.map { it.name }).distinct()
    }

    val savedRoutesFlow: Flow<List<SavedRoute>> = database.savedRouteDao().observeAll().map { list ->
        list.map {
            SavedRoute(
                id = it.id,
                name = it.name,
                originLabel = it.originLabel,
                destinationLabel = it.destinationLabel,
                originLat = it.originLat,
                originLng = it.originLng,
                destLat = it.destLat,
                destLng = it.destLng,
                travelMode = runCatching { TravelMode.valueOf(it.travelModeName) }.getOrDefault(TravelMode.DRIVING),
                distanceMeters = it.distanceMeters,
                durationSeconds = it.durationSeconds,
                geometryJson = it.geometryJson,
                createdAt = it.createdAt,
                pinnedQuickAccess = it.pinnedQuickAccess,
                usageCount = it.usageCount,
                lastUsedAt = if (it.lastUsedAt > 0L) it.lastUsedAt else it.createdAt,
                cloudDocId = it.cloudDocId
            )
        }
    }

    val searchHistoryFlow: Flow<List<SearchHistoryEntity>> = database.searchHistoryDao().observeRecent()

    val customPinsFlow: Flow<List<CustomPin>> = database.customPinDao().observeAll().map { list ->
        list.map {
            CustomPin(
                id = it.id,
                title = it.title,
                note = it.note,
                latitude = it.latitude,
                longitude = it.longitude,
                colorHex = it.colorHex,
                createdAt = it.createdAt
            )
        }
    }

    val offlineAreasFlow: Flow<List<OfflineArea>> = database.offlineAreaDao().observeAll().map { list ->
        list.map {
            OfflineArea(
                id = it.id,
                name = it.name,
                layerType = runCatching { MapLayerType.valueOf(it.layerName) }.getOrDefault(MapLayerType.TERRAIN),
                north = it.north,
                south = it.south,
                east = it.east,
                west = it.west,
                minZoom = it.minZoom,
                maxZoom = it.maxZoom,
                tileCount = it.tileCount,
                sizeBytes = it.sizeBytes,
                createdAt = it.createdAt
            )
        }
    }

    // --- Geographical Search & Reverse Geocoding (Nominatim) ---
    suspend fun searchLocations(
        query: String,
        filter: SearchCategoryFilter = SearchCategoryFilter.ALL
    ): Result<List<SearchResult>> = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return@withContext Result.success(emptyList())

        // Support direct coordinate search (e.g. "51.5074, -0.1278")
        GeoMath.parseCoordinateInput(trimmed)?.let { coords ->
            return@withContext Result.success(
                listOf(
                    SearchResult(
                        id = "coord_${coords.latitude}_${coords.longitude}",
                        title = "Coordinates (${String.format(Locale.US, "%.5f", coords.latitude)}, ${String.format(Locale.US, "%.5f", coords.longitude)})",
                        subtitle = GeoMath.formatDms(coords.latitude, coords.longitude),
                        fullAddress = "Direct geographical coordinates",
                        category = "coordinates",
                        point = coords
                    )
                )
            )
        }

        val cacheKey = "${trimmed.lowercase(Locale.US)}|${filter.name}"
        searchCache.get(cacheKey)?.let { cached ->
            return@withContext Result.success(cached)
        }

        runCatching {
            val raw = nominatim.search(query = trimmed, limit = 15)
            val mapped = raw.mapNotNull { mapNominatimDto(it) }
            val filtered = when (filter) {
                SearchCategoryFilter.ALL -> mapped
                SearchCategoryFilter.CITIES -> mapped.filter {
                    it.category in listOf("city", "town", "village", "state", "country", "administrative", "county")
                }.ifEmpty { mapped }
                SearchCategoryFilter.STREETS -> mapped.filter {
                    it.category in listOf("road", "street", "residential", "house", "building", "highway", "suburb")
                }.ifEmpty { mapped }
                SearchCategoryFilter.LANDMARKS -> mapped.filter {
                    it.category in listOf("tourism", "natural", "peak", "park", "water", "attraction", "historic", "monument")
                }.ifEmpty { mapped }
                SearchCategoryFilter.FACILITIES -> mapped.filter {
                    it.category in listOf("amenity", "shop", "office", "healthcare", "school", "hospital", "bank", "restaurant")
                }.ifEmpty { mapped }
            }
            searchCache.put(cacheKey, filtered)
            filtered
        }
    }

    suspend fun reverseGeocode(point: GeoPointData): Result<SearchResult> = withContext(Dispatchers.IO) {
        runCatching {
            val dto = nominatim.reverse(lat = point.latitude, lon = point.longitude)
            mapNominatimDto(dto) ?: SearchResult(
                id = "rev_${point.latitude}_${point.longitude}",
                title = "Selected Location",
                subtitle = String.format(Locale.US, "%.5f, %.5f", point.latitude, point.longitude),
                fullAddress = dto.displayName ?: "Pinned Map Coordinate",
                category = "pin",
                point = point
            )
        }
    }

    private fun mapNominatimDto(dto: NominatimPlaceDto): SearchResult? {
        val lat = dto.lat?.toDoubleOrNull() ?: return null
        val lon = dto.lon?.toDoubleOrNull() ?: return null
        val display = dto.displayName ?: return null
        val parts = display.split(",").map { it.trim() }
        val title = dto.name?.takeIf { it.isNotBlank() } ?: parts.firstOrNull() ?: "Location"
        val subtitle = parts.drop(1).take(3).joinToString(", ").ifBlank { display }
        val bbox = dto.boundingBox?.mapNotNull { it.toDoubleOrNull() }?.takeIf { it.size == 4 }
        return SearchResult(
            id = (dto.placeId ?: "${lat}_$lon".hashCode().toLong()).toString(),
            title = title,
            subtitle = subtitle,
            fullAddress = display,
            category = dto.osmType ?: dto.osmClass ?: "place",
            point = GeoPointData(lat, lon),
            importance = dto.importance ?: 0.0,
            boundingBox = bbox
        )
    }

    suspend fun recordSearchHistory(result: SearchResult) = withContext(Dispatchers.IO) {
        database.searchHistoryDao().upsert(
            SearchHistoryEntity(
                queryKey = result.title.lowercase(Locale.US) + "_${String.format(Locale.US, "%.3f_%.3f", result.point.latitude, result.point.longitude)}",
                displayName = result.title,
                subtitle = result.subtitle,
                latitude = result.point.latitude,
                longitude = result.point.longitude,
                timestamp = System.currentTimeMillis()
            )
        )
    }

    suspend fun deleteSearchHistoryItem(key: String) = withContext(Dispatchers.IO) {
        database.searchHistoryDao().deleteByKey(key)
    }

    suspend fun clearSearchHistory() = withContext(Dispatchers.IO) {
        database.searchHistoryDao().clearAll()
    }

    // --- Tega's Discover (Overpass API) ---
    suspend fun discoverNearbyPlaces(
        center: GeoPointData,
        category: PoiCategory,
        radiusMeters: Int = 3500
    ): Result<List<PoiPlace>> = withContext(Dispatchers.IO) {
        runCatching {
            val filter = category.overpassFilter
            val query = """
                [out:json][timeout:18];
                (
                  node$filter(around:$radiusMeters,${center.latitude},${center.longitude});
                  way$filter(around:$radiusMeters,${center.latitude},${center.longitude});
                );
                out center 40;
            """.trimIndent()
            val response = overpass.query(query)
            response.elements.mapNotNull { el ->
                val lat = el.lat ?: el.center?.lat ?: return@mapNotNull null
                val lon = el.lon ?: el.center?.lon ?: return@mapNotNull null
                val tags = el.tags ?: emptyMap()
                val name = tags["name"] ?: tags["brand"] ?: tags["operator"] ?: category.label.dropLast(1)
                val street = listOfNotNull(tags["addr:housenumber"], tags["addr:street"]).joinToString(" ")
                val city = tags["addr:city"] ?: tags["addr:suburb"] ?: tags["addr:state"]
                val addr = listOfNotNull(street.ifBlank { null }, city).joinToString(", ")
                    .ifBlank { String.format(Locale.US, "%.4f, %.4f", lat, lon) }
                val point = GeoPointData(lat, lon)
                PoiPlace(
                    id = el.id,
                    name = name,
                    category = category,
                    point = point,
                    address = addr,
                    phone = tags["phone"] ?: tags["contact:phone"],
                    website = tags["website"] ?: tags["contact:website"],
                    openingHours = tags["opening_hours"],
                    distanceMeters = GeoMath.haversineMeters(center, point)
                )
            }.sortedBy { it.distanceMeters }
        }
    }

    // --- Traffic & Transport Infrastructure (Overpass API - factual OSM data only) ---
    suspend fun fetchTransportAndRoadInfo(
        center: GeoPointData,
        radiusMeters: Int = 4000
    ): Result<List<TransportFeature>> = withContext(Dispatchers.IO) {
        runCatching {
            val query = """
                [out:json][timeout:18];
                (
                  node["public_transport"~"station|platform"]["name"](around:$radiusMeters,${center.latitude},${center.longitude});
                  node["railway"~"station|subway_entrance|tram_stop"](around:$radiusMeters,${center.latitude},${center.longitude});
                  way["highway"="construction"](around:$radiusMeters,${center.latitude},${center.longitude});
                  node["barrier"~"gate|bollard|toll_booth"](around:$radiusMeters,${center.latitude},${center.longitude});
                );
                out center 40;
            """.trimIndent()
            val response = overpass.query(query)
            response.elements.mapNotNull { el ->
                val lat = el.lat ?: el.center?.lat ?: return@mapNotNull null
                val lon = el.lon ?: el.center?.lon ?: return@mapNotNull null
                val tags = el.tags ?: emptyMap()
                val pt = GeoPointData(lat, lon)
                val dist = GeoMath.haversineMeters(center, pt)
                when {
                    tags["highway"] == "construction" -> TransportFeature(
                        id = el.id,
                        name = tags["name"] ?: "Road Under Construction",
                        type = TransportFeatureType.ROAD_CONSTRUCTION,
                        description = tags["note"] ?: tags["construction"]?.let { "Construction ($it)" } ?: "OSM tagged road works / closure",
                        point = pt,
                        distanceMeters = dist
                    )
                    tags.containsKey("barrier") -> TransportFeature(
                        id = el.id,
                        name = tags["name"] ?: "Access Restriction (${tags["barrier"]})",
                        type = TransportFeatureType.ROAD_RESTRICTION,
                        description = "Access: ${tags["access"] ?: "restricted"}",
                        point = pt,
                        distanceMeters = dist
                    )
                    else -> TransportFeature(
                        id = el.id,
                        name = tags["name"] ?: "Transit Stop",
                        type = TransportFeatureType.TRANSIT_STATION,
                        description = listOfNotNull(tags["operator"], tags["network"], tags["railway"] ?: tags["public_transport"]).joinToString(" • ").ifBlank { "Public transport station" },
                        point = pt,
                        distanceMeters = dist
                    )
                }
            }.sortedBy { it.distanceMeters }
        }
    }

    // --- Advanced Routing Engine (OSRM + Elevation Gain + Strategy Preference) ---
    suspend fun calculateRoutes(
        waypoints: List<RouteWaypoint>,
        mode: TravelMode,
        preference: RoutePreference = RoutePreference.FASTEST
    ): Result<List<RouteOption>> = withContext(Dispatchers.IO) {
        if (waypoints.size < 2) {
            return@withContext Result.failure(IllegalArgumentException("Select both origin and destination."))
        }
        runCatching {
            val coordParam = waypoints.joinToString(";") {
                "${it.point.longitude},${it.point.latitude}"
            }
            val approxDirectDist = GeoMath.haversineMeters(waypoints.first().point, waypoints.last().point)
            val probeNoMotorway = mode == TravelMode.DRIVING && approxDirectDist > 4000.0 && waypoints.size == 2

            val (primaryResp, noMotorwayResp) = coroutineScope {
                val mainDeferred = async {
                    osrm.getRoutes(
                        profile = mode.osrmProfile,
                        coordinates = coordParam,
                        alternatives = waypoints.size == 2
                    )
                }
                val ecoDeferred = async {
                    if (probeNoMotorway) {
                        runCatching {
                            osrm.getRoutes(
                                profile = mode.osrmProfile,
                                coordinates = coordParam,
                                alternatives = false,
                                exclude = "motorway"
                            )
                        }.getOrNull()
                    } else null
                }
                mainDeferred.await() to ecoDeferred.await()
            }

            if (primaryResp.code != "Ok" || primaryResp.routes.isEmpty()) {
                error("No route found for ${mode.label}.")
            }

            val rawCandidates = mutableListOf<com.example.data.remote.OsrmRouteDto>()
            rawCandidates.addAll(primaryResp.routes)
            if (noMotorwayResp != null && noMotorwayResp.code == "Ok") {
                noMotorwayResp.routes.forEach { alt ->
                    val isDup = rawCandidates.any { existing ->
                        kotlin.math.abs(existing.distance - alt.distance) < 120.0 &&
                            kotlin.math.abs(existing.duration - alt.duration) < 25.0
                    }
                    if (!isDup) rawCandidates.add(alt)
                }
            }

            val ecoScores = mutableMapOf<String, Double>()
            val enriched = coroutineScope {
                rawCandidates.take(4).mapIndexed { idx, routeDto ->
                    async {
                        val geom = routeDto.geometry?.coordinates?.mapNotNull { pair ->
                            if (pair.size >= 2) GeoPointData(pair[1], pair[0]) else null
                        } ?: emptyList()

                        val steps = routeDto.legs.flatMap { leg ->
                            leg.steps.map { step -> mapOsrmStep(step) }
                        }

                        val elevMetrics = RouteWeatherAndElevationAnalyzer.computeElevationAndMetrics(
                            openMeteo = openMeteo,
                            geometry = geom,
                            distanceMeters = routeDto.distance,
                            osrmDurationSeconds = routeDto.duration,
                            stepCount = steps.size,
                            mode = mode
                        )

                        val summary = routeDto.legs.mapNotNull { it.summary?.takeIf(String::isNotBlank) }
                            .joinToString(" → ")
                            .ifBlank { if (idx == 0) "Recommended ${mode.label} Route" else "Alternative Route ${idx + 1}" }

                        val routeId = "route_${mode.name}_${idx}_${routeDto.distance.toInt()}"
                        ecoScores[routeId] = elevMetrics.ecoCostScore

                        RouteOption(
                            id = routeId,
                            summary = summary,
                            mode = mode,
                            distanceMeters = routeDto.distance,
                            durationSeconds = elevMetrics.adjustedDurationSeconds,
                            geometry = geom,
                            steps = steps,
                            waypoints = waypoints,
                            elevationGainMeters = elevMetrics.gainMeters,
                            elevationLossMeters = elevMetrics.lossMeters,
                            elevationProfileMeters = elevMetrics.profileMeters
                        )
                    }
                }.awaitAll()
            }

            RouteWeatherAndElevationAnalyzer.rankRoutesByPreference(
                routes = enriched,
                preference = preference,
                ecoCostById = ecoScores
            )
        }
    }

    fun rerankRoutesByPreference(
        routes: List<RouteOption>,
        preference: RoutePreference
    ): List<RouteOption> {
        val ecoScores = routes.associate { route ->
            val score = when (route.mode) {
                TravelMode.DRIVING -> (route.distanceMeters / 1000.0) + (route.elevationGainMeters / 18.0) + (route.steps.size * 0.22)
                TravelMode.CYCLING -> (route.distanceMeters / 1000.0) + (route.elevationGainMeters / 10.0) + (route.steps.size * 0.12)
                TravelMode.WALKING -> (route.distanceMeters / 1000.0) + (route.elevationGainMeters / 8.0) + (route.steps.size * 0.05)
            }
            route.id to score
        }
        return RouteWeatherAndElevationAnalyzer.rankRoutesByPreference(routes, preference, ecoScores)
    }

    suspend fun analyzeRouteWeather(
        route: RouteOption,
        departureOffsetHours: Int = 0
    ): Result<RouteWeatherReport> = withContext(Dispatchers.IO) {
        RouteWeatherAndElevationAnalyzer.analyzeRouteWeather(
            openMeteo = openMeteo,
            route = route,
            departureOffsetHours = departureOffsetHours
        )
    }

    private fun mapOsrmStep(step: OsrmStepDto): RouteStep {
        val type = step.maneuver?.type ?: "continue"
        val modifier = step.maneuver?.modifier
        val road = step.name?.takeIf { it.isNotBlank() } ?: "unnamed road"
        val loc = step.maneuver?.location
        val pt = if (loc != null && loc.size >= 2) GeoPointData(loc[1], loc[0]) else GeoPointData(0.0, 0.0)
        val instruction = formatManeuverInstruction(type, modifier, road, step.maneuver?.exit)
        return RouteStep(
            instruction = instruction,
            streetName = road,
            distanceMeters = step.distance,
            durationSeconds = step.duration,
            maneuverType = type,
            maneuverModifier = modifier,
            location = pt
        )
    }

    private fun formatManeuverInstruction(
        type: String,
        modifier: String?,
        road: String,
        exit: Int?
    ): String {
        val modClean = modifier?.replace("_", " ") ?: ""
        return when (type) {
            "depart" -> "Head ${modClean.ifBlank { "forward" }} on $road"
            "arrive" -> "Arrive at your destination"
            "turn" -> "Turn $modClean onto $road".trim()
            "new name" -> "Continue onto $road"
            "merge" -> "Merge $modClean onto $road".trim()
            "on ramp", "off ramp" -> "Take ramp $modClean onto $road".trim()
            "fork" -> "Keep $modClean at the fork onto $road".trim()
            "roundabout", "rotary" -> if (exit != null) "At roundabout, take exit $exit onto $road" else "Enter roundabout onto $road"
            "end of road" -> "At end of road, turn $modClean onto $road".trim()
            else -> if (modClean.isNotBlank()) "Continue $modClean on $road" else "Continue on $road"
        }
    }

    // --- Weather Intelligence (Open-Meteo + Offline Cache) ---
    suspend fun fetchWeather(
        point: GeoPointData,
        locationLabel: String
    ): Result<WeatherReport> = withContext(Dispatchers.IO) {
        val cacheKey = String.format(Locale.US, "%.2f_%.2f", point.latitude, point.longitude)
        val adapter = moshi.adapter(OpenMeteoForecastDto::class.java)

        val networkResult = runCatching {
            val dto = openMeteo.getForecast(latitude = point.latitude, longitude = point.longitude)
            val json = adapter.toJson(dto)
            database.cachedWeatherDao().upsert(
                CachedWeatherEntity(
                    cacheKey = cacheKey,
                    locationLabel = locationLabel,
                    latitude = point.latitude,
                    longitude = point.longitude,
                    payloadJson = json,
                    updatedAt = System.currentTimeMillis()
                )
            )
            mapWeatherDto(dto, locationLabel, point, System.currentTimeMillis(), isFromCache = false)
        }

        if (networkResult.isSuccess) return@withContext networkResult

        // Fallback to cached weather when offline
        val cached = database.cachedWeatherDao().getByKey(cacheKey)
            ?: database.cachedWeatherDao().getLatest()
        if (cached != null) {
            val parsed = runCatching { adapter.fromJson(cached.payloadJson) }.getOrNull()
            if (parsed != null) {
                return@withContext Result.success(
                    mapWeatherDto(
                        dto = parsed,
                        locationLabel = cached.locationLabel,
                        point = GeoPointData(cached.latitude, cached.longitude),
                        updatedAt = cached.updatedAt,
                        isFromCache = true
                    )
                )
            }
        }
        networkResult
    }

    private fun mapWeatherDto(
        dto: OpenMeteoForecastDto,
        locationLabel: String,
        point: GeoPointData,
        updatedAt: Long,
        isFromCache: Boolean
    ): WeatherReport {
        val curr = dto.current
        val weatherCode = curr?.weatherCode ?: 0
        val (title, desc) = WmoCodeMapper.describe(weatherCode)

        val hourlyTimes = dto.hourly?.time ?: emptyList()
        val hourlyList = hourlyTimes.take(24).mapIndexed { i, timeStr ->
            val hourText = timeStr.substringAfter("T", timeStr).take(5)
            HourlyForecast(
                isoTime = timeStr,
                hourLabel = hourText,
                temperatureCelsius = dto.hourly?.temperature2m?.getOrNull(i) ?: 0.0,
                rainProbabilityPercent = dto.hourly?.precipitationProbability?.getOrNull(i) ?: 0,
                precipitationMm = dto.hourly?.precipitation?.getOrNull(i) ?: 0.0,
                windSpeedKmh = dto.hourly?.windSpeed10m?.getOrNull(i) ?: 0.0,
                weatherCode = dto.hourly?.weatherCode?.getOrNull(i) ?: 0,
                isDay = (dto.hourly?.isDay?.getOrNull(i) ?: 1) == 1
            )
        }

        val dailyTimes = dto.daily?.time ?: emptyList()
        val inFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val outFmt = SimpleDateFormat("EEE, MMM d", Locale.getDefault())
        val dailyList = dailyTimes.mapIndexed { i, dateStr ->
            val label = if (i == 0) "Today" else runCatching {
                inFmt.parse(dateStr)?.let { outFmt.format(it) } ?: dateStr
            }.getOrDefault(dateStr)
            val dCode = dto.daily?.weatherCode?.getOrNull(i) ?: 0
            DailyForecast(
                isoDate = dateStr,
                dayLabel = label,
                weatherCode = dCode,
                conditionTitle = WmoCodeMapper.describe(dCode).first,
                tempMaxCelsius = dto.daily?.temperature2mMax?.getOrNull(i) ?: 0.0,
                tempMinCelsius = dto.daily?.temperature2mMin?.getOrNull(i) ?: 0.0,
                precipitationSumMm = dto.daily?.precipitationSum?.getOrNull(i) ?: 0.0,
                rainProbabilityMaxPercent = dto.daily?.precipitationProbabilityMax?.getOrNull(i) ?: 0,
                windSpeedMaxKmh = dto.daily?.windSpeed10mMax?.getOrNull(i) ?: 0.0,
                uvIndexMax = dto.daily?.uvIndexMax?.getOrNull(i) ?: 0.0
            )
        }

        val currentRainProb = hourlyList.firstOrNull()?.rainProbabilityPercent
            ?: dailyList.firstOrNull()?.rainProbabilityMaxPercent ?: 0
        val currentUv = hourlyList.firstOrNull()?.let { dto.hourly?.uvIndex?.getOrNull(0) } ?: 0.0
        val currentVis = dto.hourly?.visibility?.getOrNull(0)
        val windSpeed = curr?.windSpeed10m ?: 0.0

        val advisories = WmoCodeMapper.deriveAdvisories(
            weatherCode = weatherCode,
            windSpeedKmh = windSpeed,
            uvIndex = currentUv,
            rainProbability = currentRainProb,
            visibilityMeters = currentVis
        )

        return WeatherReport(
            locationLabel = locationLabel,
            point = point,
            temperatureCelsius = curr?.temperature2m ?: 0.0,
            feelsLikeCelsius = curr?.apparentTemperature ?: 0.0,
            weatherCode = weatherCode,
            conditionTitle = title,
            conditionDescription = desc,
            isDay = (curr?.isDay ?: 1) == 1,
            humidityPercent = curr?.relativeHumidity2m ?: 0,
            windSpeedKmh = windSpeed,
            windDirectionDegrees = curr?.windDirection10m ?: 0,
            pressureHpa = curr?.surfacePressure ?: 1013.0,
            precipitationMm = curr?.precipitation ?: 0.0,
            rainProbabilityPercent = currentRainProb,
            uvIndex = currentUv,
            visibilityMeters = currentVis,
            hourlyForecast = hourlyList,
            dailyForecast = dailyList,
            advisories = advisories,
            updatedAtEpochMs = updatedAt,
            isFromCache = isFromCache
        )
    }

    suspend fun fetchElevationMeters(point: GeoPointData): Double? = withContext(Dispatchers.IO) {
        runCatching {
            openMeteo.getElevation(point.latitude, point.longitude).elevation.firstOrNull()
        }.getOrNull()
    }

    suspend fun fetchLatestRainRadarFrame(): Pair<String, String>? = withContext(Dispatchers.IO) {
        runCatching {
            val resp = rainViewer.getWeatherMaps()
            val frame = resp.radar?.past?.lastOrNull() ?: resp.radar?.nowcast?.firstOrNull()
            if (frame != null && frame.path.isNotBlank()) {
                resp.host to frame.path
            } else null
        }.getOrNull()
    }

    // --- Saved Places, Folders, Routes, Pins, Offline Areas ---
    suspend fun savePlace(place: SavedPlace): Long = withContext(Dispatchers.IO) {
        if (place.folderName.isNotBlank()) {
            database.folderDao().insert(FolderEntity(place.folderName))
        }
        database.savedPlaceDao().insert(
            SavedPlaceEntity(
                id = place.id,
                name = place.name,
                address = place.address,
                notes = place.notes,
                folderName = place.folderName.ifBlank { "General" },
                typeName = place.type.name,
                latitude = place.latitude,
                longitude = place.longitude,
                elevationMeters = place.elevationMeters,
                createdAt = place.createdAt
            )
        )
    }

    suspend fun deleteSavedPlace(id: Long) = withContext(Dispatchers.IO) {
        database.savedPlaceDao().deleteById(id)
    }

    suspend fun createFolder(name: String) = withContext(Dispatchers.IO) {
        if (name.isNotBlank()) database.folderDao().insert(FolderEntity(name.trim()))
    }

    suspend fun saveRoute(
        route: RouteOption,
        customName: String,
        pinnedQuickAccess: Boolean = false
    ): Long = withContext(Dispatchers.IO) {
        val geomArr = JSONArray()
        route.geometry.forEach { pt ->
            geomArr.put(JSONArray().put(pt.latitude).put(pt.longitude))
        }
        val origin = route.waypoints.first()
        val dest = route.waypoints.last()
        val now = System.currentTimeMillis()
        val entity = SavedRouteEntity(
            name = customName.ifBlank { "${origin.label} → ${dest.label}" },
            originLabel = origin.label,
            destinationLabel = dest.label,
            originLat = origin.point.latitude,
            originLng = origin.point.longitude,
            destLat = dest.point.latitude,
            destLng = dest.point.longitude,
            travelModeName = route.mode.name,
            distanceMeters = route.distanceMeters,
            durationSeconds = route.durationSeconds,
            geometryJson = geomArr.toString(),
            createdAt = now,
            pinnedQuickAccess = pinnedQuickAccess,
            usageCount = 1,
            lastUsedAt = now
        )
        val localId = database.savedRouteDao().insert(entity)
        val signedInUid = cloudSavedRoutes?.currentSignedInUid()
        if (signedInUid != null) {
            val savedEntity = database.savedRouteDao().getById(localId) ?: entity.copy(id = localId)
            cloudSavedRoutes.upsertSavedRoute(signedInUid, savedEntity).onSuccess { docId ->
                database.savedRouteDao().update(savedEntity.copy(cloudDocId = docId))
            }
        }
        localId
    }

    suspend fun renameSavedRoute(id: Long, newName: String): Unit = withContext(Dispatchers.IO) {
        val existing = database.savedRouteDao().getById(id) ?: return@withContext
        val updated = existing.copy(name = newName.trim().ifBlank { existing.name }.take(80))
        database.savedRouteDao().update(updated)
        val signedInUid = cloudSavedRoutes?.currentSignedInUid()
        if (signedInUid != null) {
            cloudSavedRoutes.upsertSavedRoute(signedInUid, updated).onSuccess { docId ->
                if (updated.cloudDocId != docId) {
                    database.savedRouteDao().update(updated.copy(cloudDocId = docId))
                }
            }
        }
    }

    suspend fun togglePinSavedRoute(id: Long): Unit = withContext(Dispatchers.IO) {
        val existing = database.savedRouteDao().getById(id) ?: return@withContext
        val updated = existing.copy(pinnedQuickAccess = !existing.pinnedQuickAccess)
        database.savedRouteDao().update(updated)
        val signedInUid = cloudSavedRoutes?.currentSignedInUid()
        if (signedInUid != null) {
            cloudSavedRoutes.upsertSavedRoute(signedInUid, updated).onSuccess { docId ->
                if (updated.cloudDocId != docId) {
                    database.savedRouteDao().update(updated.copy(cloudDocId = docId))
                }
            }
        }
    }

    suspend fun recordSavedRouteUsed(id: Long): Unit = withContext(Dispatchers.IO) {
        val existing = database.savedRouteDao().getById(id) ?: return@withContext
        val updated = existing.copy(
            usageCount = existing.usageCount + 1,
            lastUsedAt = System.currentTimeMillis()
        )
        database.savedRouteDao().update(updated)
        val signedInUid = cloudSavedRoutes?.currentSignedInUid()
        if (signedInUid != null) {
            cloudSavedRoutes.upsertSavedRoute(signedInUid, updated).onSuccess { docId ->
                if (updated.cloudDocId != docId) {
                    database.savedRouteDao().update(updated.copy(cloudDocId = docId))
                }
            }
        }
    }

    suspend fun deleteSavedRoute(id: Long): Unit = withContext(Dispatchers.IO) {
        val existing = database.savedRouteDao().getById(id)
        database.savedRouteDao().deleteById(id)
        val signedInUid = cloudSavedRoutes?.currentSignedInUid()
        if (signedInUid != null && existing != null && existing.cloudDocId.isNotBlank()) {
            cloudSavedRoutes.deleteSavedRoute(signedInUid, existing.cloudDocId)
        }
    }

    suspend fun syncSavedRoutesWithCloud(uid: String): Result<Int> = withContext(Dispatchers.IO) {
        val cloud = cloudSavedRoutes ?: return@withContext Result.success(0)
        runCatching {
            val localList = database.savedRouteDao().getAllOnce()
            // 1. Push any local routes that don't have a cloudDocId yet
            localList.filter { it.cloudDocId.isBlank() }.forEach { local ->
                cloud.upsertSavedRoute(uid, local).onSuccess { docId ->
                    database.savedRouteDao().update(local.copy(cloudDocId = docId))
                }
            }

            // 2. Pull cloud routes and merge into local Room DB
            val remoteList = cloud.fetchCloudSavedRoutes(uid).getOrThrow()
            var syncedCount = 0
            remoteList.forEach { remote ->
                val byDoc = database.savedRouteDao().getByCloudDocId(remote.docId)
                if (byDoc != null) {
                    val mergedUsage = maxOf(byDoc.usageCount, remote.usageCount)
                    val mergedLastUsed = maxOf(byDoc.lastUsedAt, remote.lastUsedAtMs)
                    val preferRemoteMeta = remote.lastUsedAtMs >= byDoc.lastUsedAt
                    val updated = byDoc.copy(
                        name = if (preferRemoteMeta) remote.name else byDoc.name,
                        pinnedQuickAccess = if (preferRemoteMeta) remote.pinnedQuickAccess else byDoc.pinnedQuickAccess,
                        usageCount = mergedUsage,
                        lastUsedAt = mergedLastUsed
                    )
                    if (updated != byDoc) {
                        database.savedRouteDao().update(updated)
                    }
                    syncedCount++
                } else {
                    // Check if same origin/dest/name already exists locally without matching docId
                    val nearMatch = database.savedRouteDao().getAllOnce().firstOrNull { local ->
                        local.name.equals(remote.name, ignoreCase = true) &&
                            kotlin.math.abs(local.originLat - remote.originLat) < 0.001 &&
                            kotlin.math.abs(local.destLat - remote.destLat) < 0.001
                    }
                    if (nearMatch != null) {
                        database.savedRouteDao().update(
                            nearMatch.copy(
                                cloudDocId = remote.docId,
                                pinnedQuickAccess = nearMatch.pinnedQuickAccess || remote.pinnedQuickAccess,
                                usageCount = maxOf(nearMatch.usageCount, remote.usageCount),
                                lastUsedAt = maxOf(nearMatch.lastUsedAt, remote.lastUsedAtMs)
                            )
                        )
                    } else {
                        database.savedRouteDao().insert(
                            SavedRouteEntity(
                                name = remote.name,
                                originLabel = remote.originLabel,
                                destinationLabel = remote.destinationLabel,
                                originLat = remote.originLat,
                                originLng = remote.originLng,
                                destLat = remote.destLat,
                                destLng = remote.destLng,
                                travelModeName = remote.travelModeName,
                                distanceMeters = remote.distanceMeters,
                                durationSeconds = remote.durationSeconds,
                                geometryJson = remote.geometryJson,
                                createdAt = remote.lastUsedAtMs.takeIf { it > 0L } ?: System.currentTimeMillis(),
                                pinnedQuickAccess = remote.pinnedQuickAccess,
                                usageCount = remote.usageCount,
                                lastUsedAt = remote.lastUsedAtMs,
                                cloudDocId = remote.docId
                            )
                        )
                    }
                    syncedCount++
                }
            }
            syncedCount
        }
    }

    suspend fun applyCloudSavedRoutesSnapshot(remoteList: List<CloudSavedRouteDto>): Unit = withContext(Dispatchers.IO) {
        remoteList.forEach { remote ->
            val existing = database.savedRouteDao().getByCloudDocId(remote.docId)
            if (existing != null) {
                val preferRemote = remote.lastUsedAtMs >= existing.lastUsedAt
                val updated = existing.copy(
                    name = if (preferRemote) remote.name else existing.name,
                    pinnedQuickAccess = if (preferRemote) remote.pinnedQuickAccess else existing.pinnedQuickAccess,
                    usageCount = maxOf(existing.usageCount, remote.usageCount),
                    lastUsedAt = maxOf(existing.lastUsedAt, remote.lastUsedAtMs)
                )
                if (updated != existing) {
                    database.savedRouteDao().update(updated)
                }
            } else {
                val nearMatch = database.savedRouteDao().getAllOnce().firstOrNull { local ->
                    local.cloudDocId.isBlank() &&
                        local.name.equals(remote.name, ignoreCase = true) &&
                        kotlin.math.abs(local.originLat - remote.originLat) < 0.001 &&
                        kotlin.math.abs(local.destLat - remote.destLat) < 0.001
                }
                if (nearMatch != null) {
                    database.savedRouteDao().update(nearMatch.copy(cloudDocId = remote.docId))
                } else {
                    database.savedRouteDao().insert(
                        SavedRouteEntity(
                            name = remote.name,
                            originLabel = remote.originLabel,
                            destinationLabel = remote.destinationLabel,
                            originLat = remote.originLat,
                            originLng = remote.originLng,
                            destLat = remote.destLat,
                            destLng = remote.destLng,
                            travelModeName = remote.travelModeName,
                            distanceMeters = remote.distanceMeters,
                            durationSeconds = remote.durationSeconds,
                            geometryJson = remote.geometryJson,
                            createdAt = remote.lastUsedAtMs.takeIf { it > 0L } ?: System.currentTimeMillis(),
                            pinnedQuickAccess = remote.pinnedQuickAccess,
                            usageCount = remote.usageCount,
                            lastUsedAt = remote.lastUsedAtMs,
                            cloudDocId = remote.docId
                        )
                    )
                }
            }
        }
    }

    suspend fun upsertCustomPin(pin: CustomPin): Long = withContext(Dispatchers.IO) {
        database.customPinDao().insert(
            CustomPinEntity(
                id = pin.id,
                title = pin.title,
                note = pin.note,
                latitude = pin.latitude,
                longitude = pin.longitude,
                colorHex = pin.colorHex,
                createdAt = pin.createdAt
            )
        )
    }

    suspend fun deleteCustomPin(id: Long) = withContext(Dispatchers.IO) {
        database.customPinDao().deleteById(id)
    }

    suspend fun insertOfflineArea(area: OfflineArea): Long = withContext(Dispatchers.IO) {
        database.offlineAreaDao().insert(
            OfflineAreaEntity(
                id = area.id,
                name = area.name,
                layerName = area.layerType.name,
                north = area.north,
                south = area.south,
                east = area.east,
                west = area.west,
                minZoom = area.minZoom,
                maxZoom = area.maxZoom,
                tileCount = area.tileCount,
                sizeBytes = area.sizeBytes,
                createdAt = area.createdAt
            )
        )
    }

    suspend fun deleteOfflineArea(id: Long) = withContext(Dispatchers.IO) {
        database.offlineAreaDao().deleteById(id)
    }

    suspend fun clearAllUserData() = withContext(Dispatchers.IO) {
        database.savedPlaceDao().clearAll()
        database.savedRouteDao().clearAll()
        database.searchHistoryDao().clearAll()
        database.customPinDao().clearAll()
        database.offlineAreaDao().clearAll()
        database.cachedWeatherDao().clearAll()
    }

    // --- GeoJSON Export & Import ---
    fun exportSavedPlacesToGeoJson(places: List<SavedPlace>, pins: List<CustomPin>): String {
        val features = JSONArray()
        places.forEach { place ->
            val props = JSONObject()
                .put("kind", "saved_place")
                .put("name", place.name)
                .put("address", place.address)
                .put("notes", place.notes)
                .put("folder", place.folderName)
                .put("type", place.type.name)
            val geom = JSONObject()
                .put("type", "Point")
                .put("coordinates", JSONArray().put(place.longitude).put(place.latitude))
            features.put(
                JSONObject()
                    .put("type", "Feature")
                    .put("properties", props)
                    .put("geometry", geom)
            )
        }
        pins.forEach { pin ->
            val props = JSONObject()
                .put("kind", "custom_pin")
                .put("name", pin.title)
                .put("notes", pin.note)
                .put("color", pin.colorHex)
            val geom = JSONObject()
                .put("type", "Point")
                .put("coordinates", JSONArray().put(pin.longitude).put(pin.latitude))
            features.put(
                JSONObject()
                    .put("type", "Feature")
                    .put("properties", props)
                    .put("geometry", geom)
            )
        }
        return JSONObject()
            .put("type", "FeatureCollection")
            .put("generator", "Tega's Map")
            .put("features", features)
            .toString(2)
    }

    suspend fun importGeoJson(rawJson: String): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val root = JSONObject(rawJson)
            val features = root.getJSONArray("features")
            var importedCount = 0
            for (i in 0 until features.length()) {
                val feat = features.optJSONObject(i) ?: continue
                val geom = feat.optJSONObject("geometry") ?: continue
                if (geom.optString("type") != "Point") continue
                val coords = geom.optJSONArray("coordinates") ?: continue
                if (coords.length() < 2) continue
                val lon = coords.optDouble(0, Double.NaN)
                val lat = coords.optDouble(1, Double.NaN)
                if (lat.isNaN() || lon.isNaN()) continue
                val props = feat.optJSONObject("properties") ?: JSONObject()
                val name = props.optString("name").ifBlank { "Imported Place ${i + 1}" }
                val address = props.optString("address").ifBlank { String.format(Locale.US, "%.5f, %.5f", lat, lon) }
                val notes = props.optString("notes", "")
                val folder = props.optString("folder").ifBlank { "Imported" }
                val typeStr = props.optString("type", SavedPlaceType.FAVOURITE.name)
                val type = runCatching { SavedPlaceType.valueOf(typeStr) }.getOrDefault(SavedPlaceType.FAVOURITE)
                savePlace(
                    SavedPlace(
                        name = name,
                        address = address,
                        notes = notes,
                        folderName = folder,
                        type = type,
                        latitude = lat,
                        longitude = lon
                    )
                )
                importedCount++
            }
            importedCount
        }
    }
}
