package com.example

import com.example.data.remote.OpenMeteoApi
import com.example.data.remote.OpenMeteoCurrentDto
import com.example.data.remote.OpenMeteoElevationDto
import com.example.data.remote.OpenMeteoForecastDto
import com.example.data.remote.OpenMeteoHourlyDto
import com.example.domain.model.GeoPointData
import com.example.domain.model.RouteOption
import com.example.domain.model.RoutePreference
import com.example.domain.model.RouteWaypoint
import com.example.domain.model.RouteWeatherStatus
import com.example.domain.model.TravelMode
import com.example.services.RouteWeatherAndElevationAnalyzer
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class RouteWeatherAndElevationUnitTest {

    @Test
    fun `rankRoutesByPreference sorts Fastest, Shortest, and Eco-Friendly accurately`() {
        val waypoints = listOf(
            RouteWaypoint("Origin", GeoPointData(51.50, -0.12)),
            RouteWaypoint("Dest", GeoPointData(51.60, -0.10))
        )
        val fastHighway = RouteOption(
            id = "fast",
            summary = "Highway A1",
            mode = TravelMode.DRIVING,
            distanceMeters = 18_000.0,
            durationSeconds = 900.0,
            geometry = listOf(GeoPointData(51.50, -0.12), GeoPointData(51.60, -0.10)),
            steps = emptyList(),
            waypoints = waypoints,
            elevationGainMeters = 240.0
        )
        val shortDirect = RouteOption(
            id = "short",
            summary = "Direct Hill Rd",
            mode = TravelMode.DRIVING,
            distanceMeters = 12_000.0,
            durationSeconds = 1200.0,
            geometry = listOf(GeoPointData(51.50, -0.12), GeoPointData(51.60, -0.10)),
            steps = emptyList(),
            waypoints = waypoints,
            elevationGainMeters = 320.0
        )
        val flatEco = RouteOption(
            id = "eco",
            summary = "Valley Parkway",
            mode = TravelMode.DRIVING,
            distanceMeters = 13_500.0,
            durationSeconds = 1100.0,
            geometry = listOf(GeoPointData(51.50, -0.12), GeoPointData(51.60, -0.10)),
            steps = emptyList(),
            waypoints = waypoints,
            elevationGainMeters = 25.0
        )

        val candidates = listOf(shortDirect, flatEco, fastHighway)
        val ecoCosts = mapOf("fast" to 31.3, "short" to 29.7, "eco" to 14.9)

        val fastestRanked = RouteWeatherAndElevationAnalyzer.rankRoutesByPreference(candidates, RoutePreference.FASTEST, ecoCosts)
        assertEquals("fast", fastestRanked.first().id)

        val shortestRanked = RouteWeatherAndElevationAnalyzer.rankRoutesByPreference(candidates, RoutePreference.SHORTEST, ecoCosts)
        assertEquals("short", shortestRanked.first().id)

        val ecoRanked = RouteWeatherAndElevationAnalyzer.rankRoutesByPreference(candidates, RoutePreference.ECO_FRIENDLY, ecoCosts)
        assertEquals("eco", ecoRanked.first().id)
    }

    @Test
    fun `analyzeRouteWeather flags unfavorable midpoint storm and suggests cleaner departure window`() = runBlocking {
        val now = System.currentTimeMillis()
        val fmt = SimpleDateFormat("yyyy-MM-dd'T'HH:00", Locale.US)
        val hourlyTimes = (0 until 24).map { h -> fmt.format(Date(now + h * 3_600_000L)) }

        val fakeApi = object : OpenMeteoApi {
            override suspend fun getForecast(
                latitude: Double,
                longitude: Double,
                current: String,
                hourly: String,
                daily: String,
                timezone: String,
                forecastDays: Int
            ): OpenMeteoForecastDto {
                val isMidpointStorm = kotlin.math.abs(latitude - 51.55) < 0.02
                // Storm at hour 0..1 on midpoint, clears completely by hour +2
                val codes = (0 until 24).map { h -> if (isMidpointStorm && h <= 1) 95 else 1 }
                val precip = (0 until 24).map { h -> if (isMidpointStorm && h <= 1) 8.5 else 0.0 }
                val prob = (0 until 24).map { h -> if (isMidpointStorm && h <= 1) 90 else 5 }
                val winds = (0 until 24).map { h -> if (isMidpointStorm && h <= 1) 62.0 else 12.0 }
                val temps = List(24) { 16.0 }
                val vis = List(24) { 10_000.0 }
                val uv = List(24) { 2.0 }
                val day = List(24) { 1 }
                return OpenMeteoForecastDto(
                    latitude = latitude,
                    longitude = longitude,
                    current = OpenMeteoCurrentDto(temperature2m = 16.0, weatherCode = codes.first()),
                    hourly = OpenMeteoHourlyDto(
                        time = hourlyTimes,
                        temperature2m = temps,
                        precipitationProbability = prob,
                        precipitation = precip,
                        weatherCode = codes,
                        visibility = vis,
                        windSpeed10m = winds,
                        uvIndex = uv,
                        isDay = day
                    )
                )
            }

            override suspend fun getElevation(latitude: Double, longitude: Double) = OpenMeteoElevationDto(listOf(15.0))
            override suspend fun getElevationsBatch(latitudesCsv: String, longitudesCsv: String) =
                OpenMeteoElevationDto(listOf(10.0, 45.0, 20.0))
        }

        val route = RouteOption(
            id = "test_route",
            summary = "Test Journey",
            mode = TravelMode.DRIVING,
            distanceMeters = 14_000.0,
            durationSeconds = 1800.0,
            geometry = listOf(
                GeoPointData(51.50, -0.12),
                GeoPointData(51.55, -0.11),
                GeoPointData(51.60, -0.10)
            ),
            steps = emptyList(),
            waypoints = listOf(
                RouteWaypoint("Start", GeoPointData(51.50, -0.12)),
                RouteWaypoint("Goal", GeoPointData(51.60, -0.10))
            )
        )

        val result = RouteWeatherAndElevationAnalyzer.analyzeRouteWeather(fakeApi, route)
        assertTrue(result.isSuccess)
        val report = result.getOrThrow()
        assertEquals(RouteWeatherStatus.UNFAVORABLE, report.overallStatus)
        assertTrue(report.hazards.isNotEmpty())
        assertNotNull(report.suggestedDepartureLabel)
        assertTrue(report.suggestedDepartureLabel!!.contains("hour"))
        assertTrue(report.suggestedDepartureReason!!.contains("clear"))
    }
}
