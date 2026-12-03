package com.example.domain.model

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

object GeoMath {
    private const val EARTH_RADIUS_METERS = 6_371_008.8

    fun haversineMeters(a: GeoPointData, b: GeoPointData): Double {
        val lat1 = Math.toRadians(a.latitude)
        val lat2 = Math.toRadians(b.latitude)
        val dLat = lat2 - lat1
        val dLon = Math.toRadians(b.longitude - a.longitude)
        val h = sin(dLat / 2) * sin(dLat / 2) +
            cos(lat1) * cos(lat2) * sin(dLon / 2) * sin(dLon / 2)
        val c = 2 * atan2(sqrt(h), sqrt(1 - h))
        return EARTH_RADIUS_METERS * c
    }

    fun polylineDistanceMeters(points: List<GeoPointData>): Double {
        if (points.size < 2) return 0.0
        var total = 0.0
        for (i in 0 until points.lastIndex) {
            total += haversineMeters(points[i], points[i + 1])
        }
        return total
    }

    /**
     * Computes spherical excess geodesic polygon area in square meters.
     */
    fun sphericalPolygonAreaSqMeters(points: List<GeoPointData>): Double {
        if (points.size < 3) return 0.0
        var total = 0.0
        val count = points.size
        for (i in 0 until count) {
            val p1 = points[i]
            val p2 = points[(i + 1) % count]
            val lat1 = Math.toRadians(p1.latitude)
            val lat2 = Math.toRadians(p2.latitude)
            val lon1 = Math.toRadians(p1.longitude)
            val lon2 = Math.toRadians(p2.longitude)
            total += (lon2 - lon1) * (2 + sin(lat1) + sin(lat2))
        }
        return abs(total * EARTH_RADIUS_METERS * EARTH_RADIUS_METERS / 2.0)
    }

    fun distanceToPolylineMeters(point: GeoPointData, polyline: List<GeoPointData>): Double {
        if (polyline.isEmpty()) return Double.MAX_VALUE
        if (polyline.size == 1) return haversineMeters(point, polyline.first())
        var minDistance = Double.MAX_VALUE
        for (i in 0 until polyline.lastIndex) {
            val d = distanceToSegmentMeters(point, polyline[i], polyline[i + 1])
            if (d < minDistance) minDistance = d
        }
        return minDistance
    }

    private fun distanceToSegmentMeters(p: GeoPointData, v: GeoPointData, w: GeoPointData): Double {
        val latScale = cos(Math.toRadians(p.latitude))
        val px = p.longitude * latScale
        val py = p.latitude
        val vx = v.longitude * latScale
        val vy = v.latitude
        val wx = w.longitude * latScale
        val wy = w.latitude
        val dx = wx - vx
        val dy = wy - vy
        val lenSq = dx * dx + dy * dy
        if (lenSq <= 1e-12) return haversineMeters(p, v)
        val t = (((px - vx) * dx + (py - vy) * dy) / lenSq).coerceIn(0.0, 1.0)
        val proj = GeoPointData(
            latitude = v.latitude + t * (w.latitude - v.latitude),
            longitude = v.longitude + t * (w.longitude - v.longitude)
        )
        return haversineMeters(p, proj)
    }

    fun bearingDegrees(from: GeoPointData, to: GeoPointData): Double {
        val lat1 = Math.toRadians(from.latitude)
        val lat2 = Math.toRadians(to.latitude)
        val dLon = Math.toRadians(to.longitude - from.longitude)
        val y = sin(dLon) * cos(lat2)
        val x = cos(lat1) * sin(lat2) - sin(lat1) * cos(lat2) * cos(dLon)
        return (Math.toDegrees(atan2(y, x)) + 360.0) % 360.0
    }

    fun formatDistance(meters: Double, imperial: Boolean): String {
        return if (imperial) {
            val feet = meters * 3.28084
            val miles = meters / 1609.344
            when {
                feet < 1000 -> "${feet.toInt()} ft"
                miles < 10 -> String.format(Locale.US, "%.1f mi", miles)
                else -> String.format(Locale.US, "%.0f mi", miles)
            }
        } else {
            when {
                meters < 1000 -> "${meters.toInt()} m"
                meters < 100_000 -> String.format(Locale.US, "%.1f km", meters / 1000.0)
                else -> String.format(Locale.US, "%.0f km", meters / 1000.0)
            }
        }
    }

    fun formatArea(sqMeters: Double, imperial: Boolean): String {
        return if (imperial) {
            val acres = sqMeters / 4046.8564224
            val sqMiles = sqMeters / 2_589_988.11
            when {
                sqMeters < 4046.86 -> String.format(Locale.US, "%.0f sq ft", sqMeters * 10.7639)
                acres < 640 -> String.format(Locale.US, "%.2f acres", acres)
                else -> String.format(Locale.US, "%.2f sq mi", sqMiles)
            }
        } else {
            when {
                sqMeters < 10_000 -> String.format(Locale.US, "%.0f m²", sqMeters)
                sqMeters < 1_000_000 -> String.format(Locale.US, "%.2f ha", sqMeters / 10_000.0)
                else -> String.format(Locale.US, "%.2f km²", sqMeters / 1_000_000.0)
            }
        }
    }

    fun formatDuration(seconds: Double): String {
        val totalMinutes = (seconds / 60.0).toInt().coerceAtLeast(1)
        val hours = totalMinutes / 60
        val mins = totalMinutes % 60
        return when {
            hours == 0 -> "$mins min"
            mins == 0 -> "$hours hr"
            else -> "${hours}h ${mins}m"
        }
    }

    fun computeEta(durationSeconds: Double): String {
        val etaMs = System.currentTimeMillis() + (durationSeconds * 1000).toLong()
        return SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(etaMs))
    }

    fun formatTemperature(celsius: Double, fahrenheit: Boolean): String {
        val value = if (fahrenheit) celsius * 9.0 / 5.0 + 32.0 else celsius
        val unit = if (fahrenheit) "°F" else "°C"
        return "${value.toInt()}$unit"
    }

    fun formatSpeed(mps: Float, imperial: Boolean): String {
        return if (imperial) {
            "${(mps * 2.23694f).toInt()} mph"
        } else {
            "${(mps * 3.6f).toInt()} km/h"
        }
    }

    fun formatDms(lat: Double, lon: Double): String {
        fun toDms(value: Double, pos: String, neg: String): String {
            val dir = if (value >= 0) pos else neg
            val absVal = abs(value)
            val deg = absVal.toInt()
            val minFull = (absVal - deg) * 60.0
            val min = minFull.toInt()
            val sec = (minFull - min) * 60.0
            return String.format(Locale.US, "%d°%02d'%04.1f\"%s", deg, min, sec, dir)
        }
        return "${toDms(lat, "N", "S")}  ${toDms(lon, "E", "W")}"
    }

    fun formatCompassDirection(degrees: Int): String {
        val dirs = listOf("N", "NE", "E", "SE", "S", "SW", "W", "NW")
        val idx = (((degrees % 360) + 360) % 360 / 45.0).let { kotlin.math.round(it).toInt() % 8 }
        return dirs[idx]
    }

    /**
     * Parses direct decimal coordinate pairs like "51.5074, -0.1278" or "6.5244 3.3792".
     */
    fun parseCoordinateInput(input: String): GeoPointData? {
        val cleaned = input.trim().replace(";", ",")
        val parts = cleaned.split(",", " ").mapNotNull { it.trim().takeIf(String::isNotEmpty) }
        if (parts.size != 2) return null
        val lat = parts[0].toDoubleOrNull() ?: return null
        val lon = parts[1].toDoubleOrNull() ?: return null
        if (lat !in -90.0..90.0 || lon !in -180.0..180.0) return null
        return GeoPointData(lat, lon)
    }

    fun estimateTileCount(north: Double, south: Double, east: Double, west: Double, minZoom: Int, maxZoom: Int): Int {
        var total = 0
        for (z in minZoom..maxZoom) {
            val n = 1 shl z
            val xMin = (((west + 180.0) / 360.0) * n).toInt().coerceIn(0, n - 1)
            val xMax = (((east + 180.0) / 360.0) * n).toInt().coerceIn(0, n - 1)
            fun latToY(lat: Double): Int {
                val rad = Math.toRadians(lat.coerceIn(-85.05, 85.05))
                return ((1.0 - kotlin.math.ln(tan(rad) + 1.0 / cos(rad)) / PI) / 2.0 * n).toInt().coerceIn(0, n - 1)
            }
            val yMin = latToY(north)
            val yMax = latToY(south)
            total += (abs(xMax - xMin) + 1) * (abs(yMax - yMin) + 1)
        }
        return total
    }
}
