package com.example.data.remote

import com.squareup.moshi.Json
import retrofit2.http.GET
import retrofit2.http.Query

data class NominatimPlaceDto(
    @Json(name = "place_id") val placeId: Long? = null,
    @Json(name = "display_name") val displayName: String? = null,
    @Json(name = "name") val name: String? = null,
    @Json(name = "lat") val lat: String? = null,
    @Json(name = "lon") val lon: String? = null,
    @Json(name = "class") val osmClass: String? = null,
    @Json(name = "type") val osmType: String? = null,
    @Json(name = "importance") val importance: Double? = null,
    @Json(name = "boundingbox") val boundingBox: List<String>? = null,
    @Json(name = "address") val address: Map<String, String>? = null
)

interface NominatimApi {
    @GET("search")
    suspend fun search(
        @Query("q") query: String,
        @Query("format") format: String = "jsonv2",
        @Query("addressdetails") addressDetails: Int = 1,
        @Query("limit") limit: Int = 12,
        @Query("accept-language") language: String = "en"
    ): List<NominatimPlaceDto>

    @GET("reverse")
    suspend fun reverse(
        @Query("lat") lat: Double,
        @Query("lon") lon: Double,
        @Query("format") format: String = "jsonv2",
        @Query("addressdetails") addressDetails: Int = 1,
        @Query("accept-language") language: String = "en"
    ): NominatimPlaceDto
}
