package com.example.data.remote

import com.squareup.moshi.Json
import retrofit2.http.GET

data class RainViewerResponseDto(
    @Json(name = "host") val host: String = "https://tilecache.rainviewer.com",
    @Json(name = "radar") val radar: RainViewerRadarDto? = null
)

data class RainViewerRadarDto(
    @Json(name = "past") val past: List<RainViewerFrameDto> = emptyList(),
    @Json(name = "nowcast") val nowcast: List<RainViewerFrameDto> = emptyList()
)

data class RainViewerFrameDto(
    @Json(name = "time") val time: Long = 0L,
    @Json(name = "path") val path: String = ""
)

interface RainViewerApi {
    @GET("public/weather-maps.json")
    suspend fun getWeatherMaps(): RainViewerResponseDto
}
