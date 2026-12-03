package com.example.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import com.example.R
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
import androidx.compose.material.icons.rounded.Air
import androidx.compose.material.icons.rounded.Compress
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Thermostat
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.domain.model.AppSection
import com.example.domain.model.GeoMath
import com.example.domain.model.HourlyForecast
import com.example.domain.model.WeatherAlertSeverity
import com.example.domain.model.WeatherOverlayType
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.WeatherConditionIcon
import com.example.ui.viewmodel.TegasMapUiState
import com.example.ui.viewmodel.TegasMapViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun WeatherScreen(
    state: TegasMapUiState,
    viewModel: TegasMapViewModel,
    modifier: Modifier = Modifier
) {
    val report = state.weatherReport
    val useF = state.settings.useFahrenheit
    val useImp = state.settings.useImperialUnits

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Card(
                shape = RoundedCornerShape(22.dp),
                elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(148.dp)
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    Image(
                        painter = painterResource(id = R.drawable.img_weather_earth),
                        contentDescription = "Orbital Earth Weather View",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    listOf(
                                        Color.Transparent,
                                        Color.Black.copy(alpha = 0.78f)
                                    )
                                )
                            )
                            .padding(14.dp),
                        contentAlignment = Alignment.BottomStart
                    ) {
                        Column {
                            Text(
                                text = "Atmospheric Earth Radar",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                            Text(
                                text = "Open-Meteo precipitation, wind vectors, and route weather forecasts",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.88f)
                            )
                        }
                    }
                }
            }
        }

        item {
            SectionHeader(
                title = "Weather Intelligence",
                subtitle = report?.let {
                    val timeFmt = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(it.updatedAtEpochMs))
                    "${it.sourceName} • Updated $timeFmt" + if (it.isFromCache) " (Offline cache)" else ""
                } ?: "Open-Meteo coordinate weather & forecasts",
                trailing = {
                    Row {
                        IconButton(
                            onClick = {
                                val target = state.gpsReading?.point ?: state.mapCenter
                                val label = if (state.gpsReading != null) "Current Location" else "Map Center"
                                viewModel.loadWeatherForPoint(target, label)
                            },
                            modifier = Modifier.testTag("weather_refresh_button")
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = "Refresh weather")
                        }
                    }
                }
            )
        }

        // Quick Actions: Current GPS / Map Center / Live Radar Map
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilledTonalButton(
                    onClick = {
                        val pt = state.gpsReading?.point ?: state.mapCenter
                        viewModel.loadWeatherForPoint(pt, if (state.gpsReading != null) "Current Location" else "Map Center")
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.MyLocation, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("My Position")
                }
                Button(
                    onClick = {
                        viewModel.selectWeatherOverlay(WeatherOverlayType.RAIN_RADAR)
                        viewModel.navigateToSection(AppSection.MAP)
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("weather_radar_map_button")
                ) {
                    Icon(Icons.Rounded.Layers, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Radar Map")
                }
            }
        }

        if (state.isLoadingWeather && report == null) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(36.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator()
                }
            }
        } else if (report == null) {
            item {
                EmptyStateCard(
                    icon = Icons.Rounded.WbSunny,
                    title = state.weatherError ?: "No Weather Loaded",
                    subtitle = "Tap refresh to fetch live Open-Meteo conditions and 7-day forecasts for your map coordinates.",
                    action = {
                        Button(onClick = { viewModel.loadWeatherForPoint(state.mapCenter, "Map Center") }) {
                            Text("Load Weather")
                        }
                    }
                )
            }
        } else {
            // Hero Current Conditions Card
            item {
                Card(
                    shape = RoundedCornerShape(26.dp),
                    elevation = CardDefaults.cardElevation(defaultElevation = 6.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    val gradientColors = if (report.isDay) {
                        listOf(Color(0xFF0A4F6E), Color(0xFF007B83), Color(0xFF1E88E5))
                    } else {
                        listOf(Color(0xFF0A192F), Color(0xFF112A46), Color(0xFF1E3A5F))
                    }
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Brush.linearGradient(gradientColors))
                            .padding(20.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = report.locationLabel,
                                    style = MaterialTheme.typography.titleLarge,
                                    color = Color.White
                                )
                                Text(
                                    text = String.format(Locale.US, "%.4f, %.4f", report.point.latitude, report.point.longitude),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White.copy(alpha = 0.75f)
                                )
                                Spacer(modifier = Modifier.height(10.dp))
                                Text(
                                    text = GeoMath.formatTemperature(report.temperatureCelsius, useF),
                                    style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.Bold),
                                    color = Color.White
                                )
                                Text(
                                    text = "${report.conditionTitle} • Feels like ${GeoMath.formatTemperature(report.feelsLikeCelsius, useF)}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = Color.White.copy(alpha = 0.92f)
                                )
                            }
                            WeatherConditionIcon(
                                weatherCode = report.weatherCode,
                                isDay = report.isDay,
                                tint = Color(0xFFFBBF24),
                                modifier = Modifier.size(64.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = report.conditionDescription,
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.86f)
                        )
                    }
                }
            }

            // Weather Alerts / Advisories
            if (report.advisories.isNotEmpty()) {
                items(report.advisories) { alert ->
                    val bg = when (alert.severity) {
                        WeatherAlertSeverity.SEVERE -> MaterialTheme.colorScheme.errorContainer
                        WeatherAlertSeverity.MODERATE -> MaterialTheme.colorScheme.tertiaryContainer
                        WeatherAlertSeverity.INFO -> MaterialTheme.colorScheme.secondaryContainer
                    }
                    val fg = when (alert.severity) {
                        WeatherAlertSeverity.SEVERE -> MaterialTheme.colorScheme.onErrorContainer
                        WeatherAlertSeverity.MODERATE -> MaterialTheme.colorScheme.onTertiaryContainer
                        WeatherAlertSeverity.INFO -> MaterialTheme.colorScheme.onSecondaryContainer
                    }
                    Surface(shape = RoundedCornerShape(18.dp), color = bg, modifier = Modifier.fillMaxWidth()) {
                        Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.Top) {
                            Icon(Icons.Rounded.Warning, contentDescription = null, tint = fg)
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text(alert.title, style = MaterialTheme.typography.titleSmall, color = fg)
                                Text(alert.description, style = MaterialTheme.typography.bodySmall, color = fg)
                            }
                        }
                    }
                }
            }

            // Atmospheric Telemetry Grid (2x3)
            item {
                val windValue = if (useImp) "${(report.windSpeedKmh * 0.621371).toInt()} mph" else "${report.windSpeedKmh.toInt()} km/h"
                val visValue = report.visibilityMeters?.let {
                    GeoMath.formatDistance(it, useImp)
                } ?: "N/A"
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        MetricTile(Icons.Rounded.WaterDrop, "Humidity", "${report.humidityPercent}%", Modifier.weight(1f))
                        MetricTile(Icons.Rounded.Air, "Wind", "$windValue ${GeoMath.formatCompassDirection(report.windDirectionDegrees)}", Modifier.weight(1f))
                        MetricTile(Icons.Rounded.Compress, "Pressure", "${report.pressureHpa.toInt()} hPa", Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        MetricTile(Icons.Rounded.WaterDrop, "Rain Chance", "${report.rainProbabilityPercent}% (${report.precipitationMm} mm)", Modifier.weight(1f))
                        MetricTile(Icons.Rounded.WbSunny, "UV Index", String.format(Locale.US, "%.1f", report.uvIndex), Modifier.weight(1f))
                        MetricTile(Icons.Rounded.Visibility, "Visibility", visValue, Modifier.weight(1f))
                    }
                }
            }

            // 24-Hour Hourly Trend Curve + Cards
            if (report.hourlyForecast.isNotEmpty()) {
                item {
                    Text("24-Hour Temperature & Rain Trend", style = MaterialTheme.typography.titleMedium)
                }
                item {
                    HourlyTempCurveCard(hourly = report.hourlyForecast, useFahrenheit = useF)
                }
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        report.hourlyForecast.forEach { hour ->
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(hour.hourLabel, style = MaterialTheme.typography.labelSmall)
                                    WeatherConditionIcon(
                                        weatherCode = hour.weatherCode,
                                        isDay = hour.isDay,
                                        modifier = Modifier.size(22.dp)
                                    )
                                    Text(
                                        text = GeoMath.formatTemperature(hour.temperatureCelsius, useF),
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "${hour.rainProbabilityPercent}%",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.secondary
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 7-Day Forecast
            if (report.dailyForecast.isNotEmpty()) {
                item {
                    Text("7-Day Forecast", style = MaterialTheme.typography.titleMedium)
                }
                items(report.dailyForecast) { day ->
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surface,
                        tonalElevation = 2.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1.2f)) {
                                Text(day.dayLabel, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    text = "${day.conditionTitle} • Rain ${day.rainProbabilityMaxPercent}%",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            WeatherConditionIcon(
                                weatherCode = day.weatherCode,
                                isDay = true,
                                modifier = Modifier.size(24.dp)
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = "${GeoMath.formatTemperature(day.tempMaxCelsius, useF)} / ${GeoMath.formatTemperature(day.tempMinCelsius, useF)}",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = String.format(Locale.US, "%.1f mm", day.precipitationSumMm),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.secondary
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
private fun MetricTile(
    icon: ImageVector,
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp,
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text(value, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun HourlyTempCurveCard(
    hourly: List<HourlyForecast>,
    useFahrenheit: Boolean
) {
    val lineColor = MaterialTheme.colorScheme.primary
    val rainColor = MaterialTheme.colorScheme.secondary
    val temps = hourly.map { if (useFahrenheit) it.temperatureCelsius * 9.0 / 5.0 + 32.0 else it.temperatureCelsius }
    val minT = (temps.minOrNull() ?: 0.0) - 1.5
    val maxT = (temps.maxOrNull() ?: 30.0) + 1.5
    val span = (maxT - minT).coerceAtLeast(1.0)

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Low ${minT.toInt() + 1}°", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("Peak ${maxT.toInt() - 1}°", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
            }
            Spacer(modifier = Modifier.height(6.dp))
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(86.dp)
            ) {
                if (temps.size < 2) return@Canvas
                val stepX = size.width / (temps.size - 1)
                val path = Path()
                temps.forEachIndexed { idx, t ->
                    val x = idx * stepX
                    val norm = ((t - minT) / span).toFloat()
                    val y = size.height - (norm * (size.height - 16f)) - 8f
                    if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)

                    // Rain probability bar behind curve
                    val rainFrac = hourly[idx].rainProbabilityPercent / 100f
                    if (rainFrac > 0.05f) {
                        val barH = rainFrac * size.height * 0.45f
                        drawLine(
                            color = rainColor.copy(alpha = 0.25f),
                            start = Offset(x, size.height),
                            end = Offset(x, size.height - barH),
                            strokeWidth = 6f,
                            cap = StrokeCap.Round
                        )
                    }
                }
                drawPath(path = path, color = lineColor, style = Stroke(width = 5f, cap = StrokeCap.Round))
            }
        }
    }
}
