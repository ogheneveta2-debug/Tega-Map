package com.example.domain.model

/**
 * Architecture boundary for future User Account, Cloud Synchronisation, and AI Query Interpretation.
 * Basic mapping, navigation, weather, and saved places operate locally without registration.
 */
data class AccountSessionState(
    val isSignedIn: Boolean = false,
    val displayName: String? = null,
    val email: String? = null,
    val lastSyncedEpochMs: Long? = null,
    val syncStatusLabel: String = "Local-first storage active (Account sync optional)"
)

interface AccountSyncGateway {
    fun getSessionState(): AccountSessionState
    suspend fun syncNow(): Result<Long>
}

class LocalOnlySyncGateway : AccountSyncGateway {
    override fun getSessionState(): AccountSessionState = AccountSessionState()
    override suspend fun syncNow(): Result<Long> =
        Result.failure(UnsupportedOperationException("Cloud account sync can be connected when user accounts are enabled."))
}

/**
 * Future-ready interface for natural-language geographic query routing (Section 22).
 */
interface NaturalLanguageGeoInterpreter {
    fun interpretIntent(query: String): GeoIntent?
}

sealed interface GeoIntent {
    data class NearbyCategorySearch(val category: PoiCategory) : GeoIntent
    data class WeatherCheck(val placeQuery: String?) : GeoIntent
    data class RouteTo(val destinationQuery: String, val mode: TravelMode?) : GeoIntent
}
