package com.example.data.remote

import com.squareup.moshi.Json
import retrofit2.http.Field
import retrofit2.http.FormUrlEncoded
import retrofit2.http.POST

data class OverpassResponseDto(
    @Json(name = "elements") val elements: List<OverpassElementDto> = emptyList()
)

data class OverpassElementDto(
    @Json(name = "type") val type: String = "",
    @Json(name = "id") val id: Long = 0L,
    @Json(name = "lat") val lat: Double? = null,
    @Json(name = "lon") val lon: Double? = null,
    @Json(name = "center") val center: OverpassCenterDto? = null,
    @Json(name = "tags") val tags: Map<String, String>? = null
)

data class OverpassCenterDto(
    @Json(name = "lat") val lat: Double,
    @Json(name = "lon") val lon: Double
)

interface OverpassApi {
    @FormUrlEncoded
    @POST("api/interpreter")
    suspend fun query(@Field("data") overpassQl: String): OverpassResponseDto
}
