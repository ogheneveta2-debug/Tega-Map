package com.example.domain.model

data class WeatherReport(
    val locationLabel: String,
    val point: GeoPointData,
    val temperatureCelsius: Double,
    val feelsLikeCelsius: Double,
    val weatherCode: Int,
    val conditionTitle: String,
    val conditionDescription: String,
    val isDay: Boolean,
    val humidityPercent: Int,
    val windSpeedKmh: Double,
    val windDirectionDegrees: Int,
    val pressureHpa: Double,
    val precipitationMm: Double,
    val rainProbabilityPercent: Int,
    val uvIndex: Double,
    val visibilityMeters: Double?,
    val hourlyForecast: List<HourlyForecast>,
    val dailyForecast: List<DailyForecast>,
    val advisories: List<WeatherAlert>,
    val updatedAtEpochMs: Long,
    val sourceName: String = "Open-Meteo",
    val isFromCache: Boolean = false
)

data class HourlyForecast(
    val isoTime: String,
    val hourLabel: String,
    val temperatureCelsius: Double,
    val rainProbabilityPercent: Int,
    val precipitationMm: Double,
    val windSpeedKmh: Double,
    val weatherCode: Int,
    val isDay: Boolean
)

data class DailyForecast(
    val isoDate: String,
    val dayLabel: String,
    val weatherCode: Int,
    val conditionTitle: String,
    val tempMaxCelsius: Double,
    val tempMinCelsius: Double,
    val precipitationSumMm: Double,
    val rainProbabilityMaxPercent: Int,
    val windSpeedMaxKmh: Double,
    val uvIndexMax: Double
)

enum class WeatherAlertSeverity { INFO, MODERATE, SEVERE }

data class WeatherAlert(
    val title: String,
    val description: String,
    val severity: WeatherAlertSeverity
)

enum class RouteWeatherStatus(val label: String) {
    CLEAR("Clear Along Route"),
    CAUTION("Weather Caution"),
    UNFAVORABLE("Unfavorable Weather")
}

data class RouteWeatherCheckpoint(
    val checkpointLabel: String,
    val point: GeoPointData,
    val fractionAlongRoute: Double,
    val etaLabel: String,
    val weatherCode: Int,
    val conditionTitle: String,
    val temperatureCelsius: Double,
    val precipitationMm: Double,
    val rainProbabilityPercent: Int,
    val windSpeedKmh: Double,
    val visibilityMeters: Double?,
    val isUnfavorable: Boolean,
    val severity: WeatherAlertSeverity,
    val hazardReason: String?
)

data class RouteWeatherReport(
    val routeId: String,
    val overallStatus: RouteWeatherStatus,
    val checkpoints: List<RouteWeatherCheckpoint>,
    val hazards: List<RouteWeatherCheckpoint>,
    val summaryMessage: String,
    val suggestedDepartureLabel: String? = null,
    val suggestedDepartureReason: String? = null,
    val alternativeDepartureHourIso: String? = null,
    val evaluatedAtEpochMs: Long = System.currentTimeMillis()
) {
    val hasWeatherWarning: Boolean
        get() = overallStatus != RouteWeatherStatus.CLEAR || hazards.isNotEmpty()
}

object WmoCodeMapper {
    fun describe(code: Int): Pair<String, String> = when (code) {
        0 -> "Clear Sky" to "Cloudless sky with unobstructed sunshine or clear night air."
        1 -> "Mainly Clear" to "Mostly sunny with isolated fair-weather clouds."
        2 -> "Partly Cloudy" to "Scattered cloud cover alternating with bright intervals."
        3 -> "Overcast" to "Continuous cloud layer across the sky."
        45, 48 -> "Fog" to "Reduced visibility due to surface mist or depositing rime fog."
        51, 53, 55 -> "Drizzle" to "Fine, steady liquid precipitation droplets."
        56, 57 -> "Freezing Drizzle" to "Supercooled drizzle that may glaze roads and surfaces."
        61 -> "Light Rain" to "Gentle rain showers; damp pavement expected."
        63 -> "Moderate Rain" to "Steady rainfall; allow extra stopping distance on roads."
        65 -> "Heavy Rain" to "Intense downpour with possible localized street ponding."
        66, 67 -> "Freezing Rain" to "Hazardous icy rain freezing on contact with surfaces."
        71, 73, 75 -> "Snowfall" to "Snow accumulation likely; monitor traction and visibility."
        77 -> "Snow Grains" to "Light frozen precipitation grains."
        80, 81, 82 -> "Rain Showers" to "Passing convective showers ranging from light to violent."
        85, 86 -> "Snow Showers" to "Intermittent wintry snow squalls."
        95 -> "Thunderstorm" to "Electrical storm activity with gusty winds and heavy rain."
        96, 99 -> "Severe Thunderstorm" to "Thunderstorm accompanied by hail and hazardous gusts."
        else -> "Variable Conditions" to "Changing atmospheric conditions reported by Open-Meteo."
    }

    fun deriveAdvisories(
        weatherCode: Int,
        windSpeedKmh: Double,
        uvIndex: Double,
        rainProbability: Int,
        visibilityMeters: Double?
    ): List<WeatherAlert> {
        val alerts = mutableListOf<WeatherAlert>()
        if (weatherCode in listOf(65, 66, 67, 75, 82, 95, 96, 99)) {
            val (title, desc) = describe(weatherCode)
            alerts.add(
                WeatherAlert(
                    title = "Weather Advisory: $title",
                    description = desc,
                    severity = WeatherAlertSeverity.SEVERE
                )
            )
        }
        if (windSpeedKmh >= 50.0) {
            alerts.add(
                WeatherAlert(
                    title = "High Wind Advisory",
                    description = "Sustained winds at ${windSpeedKmh.toInt()} km/h. Exercise caution on exposed roads and cycling routes.",
                    severity = if (windSpeedKmh >= 70.0) WeatherAlertSeverity.SEVERE else WeatherAlertSeverity.MODERATE
                )
            )
        }
        if (visibilityMeters != null && visibilityMeters < 1000.0) {
            alerts.add(
                WeatherAlert(
                    title = "Low Visibility Warning",
                    description = "Visibility reduced to ${visibilityMeters.toInt()} m. Use fog lights and reduce driving speed.",
                    severity = WeatherAlertSeverity.MODERATE
                )
            )
        }
        if (uvIndex >= 8.0) {
            alerts.add(
                WeatherAlert(
                    title = "Very High UV Index (${uvIndex.toInt()})",
                    description = "Strong solar radiation expected. Seek shade and use sun protection.",
                    severity = WeatherAlertSeverity.INFO
                )
            )
        }
        if (alerts.isEmpty() && rainProbability >= 70) {
            alerts.add(
                WeatherAlert(
                    title = "High Chance of Rain ($rainProbability%)",
                    description = "Rain likely in the current forecast window. Plan outdoor travel accordingly.",
                    severity = WeatherAlertSeverity.INFO
                )
            )
        }
        return alerts
    }

    fun isPrecipitationCode(weatherCode: Int): Boolean =
        weatherCode in listOf(51, 53, 55, 56, 57, 61, 63, 65, 66, 67, 71, 73, 75, 77, 80, 81, 82, 85, 86, 95, 96, 99)

    fun isSnowCode(weatherCode: Int): Boolean =
        weatherCode in listOf(71, 73, 75, 77, 85, 86)

    fun isStormCode(weatherCode: Int): Boolean =
        weatherCode in listOf(95, 96, 99)

    fun formatMapPrecipSummary(
        precipitationMm: Double,
        rainProbabilityPercent: Int,
        weatherCode: Int
    ): String {
        val kind = when {
            isStormCode(weatherCode) -> "Storm"
            isSnowCode(weatherCode) -> "Snow"
            precipitationMm > 0.0 -> String.format(java.util.Locale.US, "%.1fmm", precipitationMm)
            isPrecipitationCode(weatherCode) -> "Precip"
            else -> "Rain"
        }
        return if (precipitationMm > 0.0) {
            String.format(java.util.Locale.US, "%.1fmm • %d%%", precipitationMm, rainProbabilityPercent)
        } else {
            "$kind $rainProbabilityPercent%"
        }
    }
}
