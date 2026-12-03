package com.example.services

import com.example.data.remote.OpenMeteoApi
import com.example.data.remote.OpenMeteoForecastDto
import com.example.domain.model.GeoMath
import com.example.domain.model.GeoPointData
import com.example.domain.model.RouteOption
import com.example.domain.model.RoutePreference
import com.example.domain.model.RouteWeatherCheckpoint
import com.example.domain.model.RouteWeatherReport
import com.example.domain.model.RouteWeatherStatus
import com.example.domain.model.TravelMode
import com.example.domain.model.WeatherAlertSeverity
import com.example.domain.model.WmoCodeMapper
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

data class RouteElevationMetrics(
    val gainMeters: Double,
    val lossMeters: Double,
    val profileMeters: List<Double>,
    val adjustedDurationSeconds: Double,
    val ecoCostScore: Double
)

object RouteWeatherAndElevationAnalyzer {

    suspend fun computeElevationAndMetrics(
        openMeteo: OpenMeteoApi,
        geometry: List<GeoPointData>,
        distanceMeters: Double,
        osrmDurationSeconds: Double,
        stepCount: Int,
        mode: TravelMode
    ): RouteElevationMetrics {
        val samples = sampleGeometryPoints(geometry, maxPoints = 22)
        val profile = if (samples.size >= 2) {
            runCatching {
                val lats = samples.joinToString(",") { String.format(Locale.US, "%.5f", it.latitude) }
                val lons = samples.joinToString(",") { String.format(Locale.US, "%.5f", it.longitude) }
                openMeteo.getElevationsBatch(lats, lons).elevation
            }.getOrDefault(emptyList())
        } else {
            emptyList()
        }

        var gain = 0.0
        var loss = 0.0
        if (profile.size >= 2) {
            for (i in 1 until profile.size) {
                val diff = profile[i] - profile[i - 1]
                if (diff > 1.2) {
                    gain += diff
                } else if (diff < -1.2) {
                    loss += abs(diff)
                }
            }
        }

        val adjustedDuration = adjustDurationForTravelModeAndClimb(
            distanceMeters = distanceMeters,
            osrmDurationSeconds = osrmDurationSeconds,
            elevationGainMeters = gain,
            mode = mode
        )

        // Physics-inspired eco score balancing distance, elevation climb penalty, and intersection stops
        val ecoCost = when (mode) {
            TravelMode.DRIVING -> (distanceMeters / 1000.0) + (gain / 18.0) + (stepCount * 0.22)
            TravelMode.CYCLING -> (distanceMeters / 1000.0) + (gain / 10.0) + (stepCount * 0.12)
            TravelMode.WALKING -> (distanceMeters / 1000.0) + (gain / 8.0) + (stepCount * 0.05)
        }

        return RouteElevationMetrics(
            gainMeters = gain,
            lossMeters = loss,
            profileMeters = profile,
            adjustedDurationSeconds = adjustedDuration,
            ecoCostScore = ecoCost
        )
    }

    fun rankRoutesByPreference(
        routes: List<RouteOption>,
        preference: RoutePreference,
        ecoCostById: Map<String, Double>
    ): List<RouteOption> {
        if (routes.isEmpty()) return routes
        val fastestDuration = routes.minOf { it.durationSeconds }.coerceAtLeast(1.0)
        val shortestDistance = routes.minOf { it.distanceMeters }.coerceAtLeast(1.0)
        val lowestGain = routes.minOf { it.elevationGainMeters }

        val sorted = when (preference) {
            RoutePreference.FASTEST -> routes.sortedBy { it.durationSeconds }
            RoutePreference.SHORTEST -> routes.sortedBy { it.distanceMeters }
            RoutePreference.ECO_FRIENDLY -> routes.sortedBy { ecoCostById[it.id] ?: it.distanceMeters }
        }

        return sorted.mapIndexed { idx, route ->
            val tag = when {
                idx == 0 -> preference
                route.durationSeconds <= fastestDuration * 1.02 -> RoutePreference.FASTEST
                route.distanceMeters <= shortestDistance * 1.02 -> RoutePreference.SHORTEST
                else -> RoutePreference.ECO_FRIENDLY
            }
            val label = when {
                preference == RoutePreference.ECO_FRIENDLY && idx == 0 -> {
                    if (route.elevationGainMeters <= lowestGain + 5.0 && route.elevationGainMeters > 0) {
                        "Lowest climb & energy"
                    } else {
                        "Eco-optimized path"
                    }
                }
                route.durationSeconds <= fastestDuration * 1.01 -> "Fastest arrival"
                route.distanceMeters <= shortestDistance * 1.01 -> "Shortest path"
                else -> "Balanced alternative"
            }
            route.copy(
                preferenceTag = tag,
                ecoScoreLabel = label
            )
        }
    }

    suspend fun analyzeRouteWeather(
        openMeteo: OpenMeteoApi,
        route: RouteOption,
        departureOffsetHours: Int = 0
    ): Result<RouteWeatherReport> = runCatching {
        val sampleCount = if (route.distanceMeters < 15_000.0) 3 else 5
        val sampledPairs = sampleRouteCheckpoints(route.geometry, sampleCount)
        if (sampledPairs.isEmpty()) {
            error("Route geometry unavailable for weather check.")
        }

        val forecasts: List<OpenMeteoForecastDto> = coroutineScope {
            sampledPairs.map { (point, _) ->
                async {
                    openMeteo.getForecast(
                        latitude = point.latitude,
                        longitude = point.longitude,
                        forecastDays = 2
                    )
                }
            }.awaitAll()
        }

        val nowMs = System.currentTimeMillis()
        val timeFormatter = SimpleDateFormat("HH:mm", Locale.getDefault())
        val baseDepartMs = nowMs + departureOffsetHours * 3_600_000L

        val checkpoints = sampledPairs.mapIndexed { idx, (point, fraction) ->
            val dto = forecasts[idx]
            val checkpointEpochMs = baseDepartMs + (route.durationSeconds * fraction * 1000.0).toLong()
            val etaText = timeFormatter.format(Date(checkpointEpochMs))
            val label = when (idx) {
                0 -> "Start (${route.waypoints.firstOrNull()?.label ?: "Origin"})"
                sampledPairs.lastIndex -> "Destination (${route.waypoints.lastOrNull()?.label ?: "Goal"})"
                else -> "${(fraction * 100).roundToInt()}% along route"
            }

            evaluateCheckpointAtTime(
                dto = dto,
                point = point,
                fraction = fraction,
                label = label,
                targetEpochMs = checkpointEpochMs,
                etaLabel = etaText,
                mode = route.mode
            )
        }

        val hazards = checkpoints.filter { it.isUnfavorable }
        val overallStatus = when {
            hazards.any { it.severity == WeatherAlertSeverity.SEVERE } -> RouteWeatherStatus.UNFAVORABLE
            hazards.isNotEmpty() -> RouteWeatherStatus.CAUTION
            else -> RouteWeatherStatus.CLEAR
        }

        var suggestedLabel: String? = null
        var suggestedReason: String? = null
        var suggestedIso: String? = null

        if (hazards.isNotEmpty()) {
            val currentScore = hazards.sumOf { severityWeight(it.severity) }
            val candidateOffsets = listOf(1, 2, 3, 4, 6, 8, 12, 18, 24)
            var bestOffset: Int? = null
            var bestScore = currentScore
            var bestClear = false

            for (offset in candidateOffsets) {
                val candDepartMs = nowMs + offset * 3_600_000L
                val evals = sampledPairs.mapIndexed { idx, (pt, frac) ->
                    val cpMs = candDepartMs + (route.durationSeconds * frac * 1000.0).toLong()
                    evaluateCheckpointAtTime(
                        dto = forecasts[idx],
                        point = pt,
                        fraction = frac,
                        label = "",
                        targetEpochMs = cpMs,
                        etaLabel = "",
                        mode = route.mode
                    )
                }
                val score = evals.sumOf { if (it.isUnfavorable) severityWeight(it.severity) else 0 }
                if (score == 0) {
                    bestOffset = offset
                    bestClear = true
                    break
                } else if (score < bestScore) {
                    bestScore = score
                    bestOffset = offset
                }
            }

            if (bestOffset != null) {
                val targetMs = nowMs + bestOffset * 3_600_000L
                val formattedTime = timeFormatter.format(Date(targetMs))
                suggestedLabel = if (bestOffset == 1) {
                    "Depart in 1 hour ($formattedTime)"
                } else {
                    "Depart in $bestOffset hours ($formattedTime)"
                }
                suggestedReason = if (bestClear) {
                    "Open-Meteo forecasts clear conditions along the entire route if you depart around $formattedTime."
                } else {
                    "Weather severity drops noticeably along your route if you shift departure to around $formattedTime."
                }
                suggestedIso = SimpleDateFormat("yyyy-MM-dd'T'HH:mm", Locale.US).format(Date(targetMs))
            } else {
                suggestedLabel = "Consider rescheduling >24h"
                suggestedReason = "Unfavorable weather persists along this route over the next 24 hours."
            }
        }

        val summaryMessage = when (overallStatus) {
            RouteWeatherStatus.CLEAR ->
                "Open-Meteo checked ${checkpoints.size} coordinates along this ${route.mode.label.lowercase()} route — conditions look favorable."
            RouteWeatherStatus.CAUTION ->
                "${hazards.size} section(s) along your route show caution weather (${hazards.first().conditionTitle})."
            RouteWeatherStatus.UNFAVORABLE ->
                "Warning: Unfavorable weather detected at ${hazards.size} route point(s), including ${hazards.first().hazardReason ?: hazards.first().conditionTitle}."
        }

        RouteWeatherReport(
            routeId = route.id,
            overallStatus = overallStatus,
            checkpoints = checkpoints,
            hazards = hazards,
            summaryMessage = summaryMessage,
            suggestedDepartureLabel = suggestedLabel,
            suggestedDepartureReason = suggestedReason,
            alternativeDepartureHourIso = suggestedIso
        )
    }

    private fun evaluateCheckpointAtTime(
        dto: OpenMeteoForecastDto,
        point: GeoPointData,
        fraction: Double,
        label: String,
        targetEpochMs: Long,
        etaLabel: String,
        mode: TravelMode
    ): RouteWeatherCheckpoint {
        val hourly = dto.hourly
        val times = hourly?.time.orEmpty()
        val idx = findClosestHourlyIndex(times, targetEpochMs)

        val temp = hourly?.temperature2m?.getOrNull(idx) ?: dto.current?.temperature2m ?: 15.0
        val rainProb = hourly?.precipitationProbability?.getOrNull(idx) ?: 0
        val precipMm = hourly?.precipitation?.getOrNull(idx) ?: dto.current?.precipitation ?: 0.0
        val wind = hourly?.windSpeed10m?.getOrNull(idx) ?: dto.current?.windSpeed10m ?: 0.0
        val wmo = hourly?.weatherCode?.getOrNull(idx) ?: dto.current?.weatherCode ?: 0
        val visibility = hourly?.visibility?.getOrNull(idx)

        val (title, _) = WmoCodeMapper.describe(wmo)
        val reasons = mutableListOf<String>()
        var severity = WeatherAlertSeverity.INFO

        // Hazardous convective / icy / heavy precipitation codes
        if (wmo in listOf(65, 66, 67, 73, 75, 82, 86, 95, 96, 99)) {
            severity = WeatherAlertSeverity.SEVERE
            reasons.add(title)
        } else if (wmo in listOf(45, 48, 55, 56, 57, 63, 71, 81, 85)) {
            severity = maxSeverity(severity, WeatherAlertSeverity.MODERATE)
            reasons.add(title)
        }

        if (precipMm >= 4.0) {
            severity = WeatherAlertSeverity.SEVERE
            reasons.add("Heavy rain (${String.format(Locale.US, "%.1f", precipMm)} mm/h)")
        } else if (precipMm >= 1.2 || rainProb >= 70) {
            severity = maxSeverity(severity, WeatherAlertSeverity.MODERATE)
            reasons.add("Rain likely ($rainProb%, ${String.format(Locale.US, "%.1f", precipMm)} mm/h)")
        } else if ((mode == TravelMode.WALKING || mode == TravelMode.CYCLING) && (wmo in listOf(51, 53, 61, 80) || rainProb >= 55)) {
            severity = maxSeverity(severity, WeatherAlertSeverity.MODERATE)
            reasons.add("Wet outdoor conditions ($rainProb% chance)")
        }

        val windThresholdModerate = if (mode == TravelMode.DRIVING) 50.0 else 30.0
        val windThresholdSevere = if (mode == TravelMode.DRIVING) 70.0 else 48.0
        if (wind >= windThresholdSevere) {
            severity = WeatherAlertSeverity.SEVERE
            reasons.add("Severe wind gusts (${wind.toInt()} km/h)")
        } else if (wind >= windThresholdModerate) {
            severity = maxSeverity(severity, WeatherAlertSeverity.MODERATE)
            reasons.add("Strong wind (${wind.toInt()} km/h)")
        }

        if (visibility != null && visibility < 1200.0) {
            severity = maxSeverity(severity, WeatherAlertSeverity.MODERATE)
            reasons.add("Low visibility (${visibility.toInt()} m)")
        }

        if ((mode == TravelMode.WALKING || mode == TravelMode.CYCLING) && (temp >= 37.0 || temp <= -4.0)) {
            severity = maxSeverity(severity, WeatherAlertSeverity.MODERATE)
            reasons.add("Extreme temperature (${temp.toInt()}°C)")
        }

        val isUnfavorable = reasons.isNotEmpty()
        return RouteWeatherCheckpoint(
            checkpointLabel = label,
            point = point,
            fractionAlongRoute = fraction,
            etaLabel = etaLabel,
            weatherCode = wmo,
            conditionTitle = title,
            temperatureCelsius = temp,
            precipitationMm = precipMm,
            rainProbabilityPercent = rainProb,
            windSpeedKmh = wind,
            visibilityMeters = visibility,
            isUnfavorable = isUnfavorable,
            severity = severity,
            hazardReason = reasons.distinct().joinToString(" • ").ifBlank { null }
        )
    }

    private fun adjustDurationForTravelModeAndClimb(
        distanceMeters: Double,
        osrmDurationSeconds: Double,
        elevationGainMeters: Double,
        mode: TravelMode
    ): Double {
        if (distanceMeters <= 1.0) return osrmDurationSeconds
        val impliedSpeedMps = distanceMeters / osrmDurationSeconds.coerceAtLeast(1.0)
        return when (mode) {
            TravelMode.DRIVING -> {
                // OSRM driving duration + minor steep mountain grade adjustment
                osrmDurationSeconds + (elevationGainMeters * 0.25)
            }
            TravelMode.CYCLING -> {
                // Public OSRM demo often routes bike profile at car speed; enforce realistic ~17.5 km/h base if too fast
                val baseSecs = if (impliedSpeedMps > 6.8) distanceMeters / 4.85 else osrmDurationSeconds
                // Uphill cycling penalty: ~1.8s per meter climbed
                baseSecs + (elevationGainMeters * 1.8)
            }
            TravelMode.WALKING -> {
                // Realistic walking pace ~5.0 km/h + Naismith's Rule (~10 min per 100m climb = 6s/m)
                val baseSecs = if (impliedSpeedMps > 2.1) distanceMeters / 1.38 else osrmDurationSeconds
                baseSecs + (elevationGainMeters * 5.0)
            }
        }
    }

    private fun sampleGeometryPoints(geometry: List<GeoPointData>, maxPoints: Int): List<GeoPointData> {
        if (geometry.size <= maxPoints) return geometry
        val out = ArrayList<GeoPointData>(maxPoints)
        val last = geometry.lastIndex
        for (i in 0 until maxPoints) {
            val idx = ((i.toDouble() / (maxPoints - 1)) * last).roundToInt().coerceIn(0, last)
            out.add(geometry[idx])
        }
        return out
    }

    private fun sampleRouteCheckpoints(
        geometry: List<GeoPointData>,
        count: Int
    ): List<Pair<GeoPointData, Double>> {
        if (geometry.isEmpty()) return emptyList()
        if (geometry.size == 1 || count <= 1) return listOf(geometry.first() to 0.0)
        val totalDist = GeoMath.polylineDistanceMeters(geometry).coerceAtLeast(1.0)
        val fractions = (0 until count).map { it.toDouble() / (count - 1) }

        val result = mutableListOf<Pair<GeoPointData, Double>>()
        for (f in fractions) {
            val targetDist = totalDist * f
            var acc = 0.0
            var picked = geometry.last()
            for (i in 0 until geometry.lastIndex) {
                val segLen = GeoMath.haversineMeters(geometry[i], geometry[i + 1])
                if (acc + segLen >= targetDist) {
                    val ratio = if (segLen > 0) ((targetDist - acc) / segLen).coerceIn(0.0, 1.0) else 0.0
                    picked = GeoPointData(
                        latitude = geometry[i].latitude + ratio * (geometry[i + 1].latitude - geometry[i].latitude),
                        longitude = geometry[i].longitude + ratio * (geometry[i + 1].longitude - geometry[i].longitude)
                    )
                    break
                }
                acc += segLen
            }
            if (result.none { GeoMath.haversineMeters(it.first, picked) < 250.0 } || f == 0.0 || f == 1.0) {
                result.add(picked to f)
            }
        }
        return result
    }

    private fun findClosestHourlyIndex(isoTimes: List<String>, targetEpochMs: Long): Int {
        if (isoTimes.isEmpty()) return 0
        val fmt = SimpleDateFormat("yyyy-MM-dd'T'HH:mm", Locale.US)
        var bestIdx = 0
        var bestDiff = Long.MAX_VALUE
        isoTimes.forEachIndexed { idx, raw ->
            val parsed = runCatching { fmt.parse(raw)?.time }.getOrNull() ?: return@forEachIndexed
            val diff = abs(parsed - targetEpochMs)
            if (diff < bestDiff) {
                bestDiff = diff
                bestIdx = idx
            }
        }
        return bestIdx
    }

    private fun maxSeverity(a: WeatherAlertSeverity, b: WeatherAlertSeverity): WeatherAlertSeverity =
        if (a.ordinal >= b.ordinal) a else b

    private fun severityWeight(severity: WeatherAlertSeverity): Int = when (severity) {
        WeatherAlertSeverity.INFO -> 1
        WeatherAlertSeverity.MODERATE -> 2
        WeatherAlertSeverity.SEVERE -> 5
    }
}
