package com.example.data.remote

import com.squareup.moshi.Json
import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Query

data class OsrmRouteResponseDto(
    @Json(name = "code") val code: String = "",
    @Json(name = "routes") val routes: List<OsrmRouteDto> = emptyList()
)

data class OsrmRouteDto(
    @Json(name = "distance") val distance: Double = 0.0,
    @Json(name = "duration") val duration: Double = 0.0,
    @Json(name = "weight_name") val weightName: String? = null,
    @Json(name = "geometry") val geometry: OsrmGeometryDto? = null,
    @Json(name = "legs") val legs: List<OsrmLegDto> = emptyList()
)

data class OsrmGeometryDto(
    @Json(name = "coordinates") val coordinates: List<List<Double>> = emptyList(),
    @Json(name = "type") val type: String = "LineString"
)

data class OsrmLegDto(
    @Json(name = "summary") val summary: String? = null,
    @Json(name = "distance") val distance: Double = 0.0,
    @Json(name = "duration") val duration: Double = 0.0,
    @Json(name = "steps") val steps: List<OsrmStepDto> = emptyList()
)

data class OsrmStepDto(
    @Json(name = "distance") val distance: Double = 0.0,
    @Json(name = "duration") val duration: Double = 0.0,
    @Json(name = "name") val name: String? = null,
    @Json(name = "mode") val mode: String? = null,
    @Json(name = "maneuver") val maneuver: OsrmManeuverDto? = null
)

data class OsrmManeuverDto(
    @Json(name = "type") val type: String? = null,
    @Json(name = "modifier") val modifier: String? = null,
    @Json(name = "location") val location: List<Double>? = null,
    @Json(name = "exit") val exit: Int? = null
)

interface OsrmApi {
    @GET("route/v1/{profile}/{coordinates}")
    suspend fun getRoutes(
        @Path("profile") profile: String,
        @Path("coordinates", encoded = true) coordinates: String,
        @Query("alternatives") alternatives: Boolean = true,
        @Query("steps") steps: Boolean = true,
        @Query("geometries") geometries: String = "geojson",
        @Query("overview") overview: String = "full",
        @Query("exclude") exclude: String? = null
    ): OsrmRouteResponseDto
}
