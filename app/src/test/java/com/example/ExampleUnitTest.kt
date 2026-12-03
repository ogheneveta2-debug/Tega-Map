package com.example

import com.example.domain.model.ConversationThread
import com.example.domain.model.GeoMath
import com.example.domain.model.GeoPointData
import com.example.domain.model.LiveLocationShare
import com.example.domain.model.RouteOption
import com.example.domain.model.RouteStep
import com.example.domain.model.RouteWaypoint
import com.example.domain.model.RouteWeatherCheckpoint
import com.example.domain.model.RouteWeatherReport
import com.example.domain.model.RouteWeatherStatus
import com.example.domain.model.SharedJourneyItem
import com.example.domain.model.SharedJourneyStatus
import com.example.domain.model.TravelMode
import com.example.domain.model.WeatherAlertSeverity
import com.example.domain.model.WeatherOverlayType
import com.example.domain.model.WmoCodeMapper
import com.example.services.RouteVoiceGuidanceEngine
import com.example.services.WebSpeechJsBridge
import com.example.services.WebSpeechSynthesisGateway
import com.example.services.WebSpeechUtterance
import com.google.firebase.Timestamp
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Date

class ExampleUnitTest {

    @Test
    fun haversine_londonToParis_isAccurate() {
        val london = GeoPointData(51.5074, -0.1278)
        val paris = GeoPointData(48.8566, 2.3522)
        val distanceKm = GeoMath.haversineMeters(london, paris) / 1000.0
        assertTrue("Expected ~343.5 km, got $distanceKm", distanceKm in 340.0..348.0)
    }

    @Test
    fun sphericalPolygonArea_oneDegreeSquareAtEquator() {
        val poly = listOf(
            GeoPointData(0.0, 0.0),
            GeoPointData(0.0, 1.0),
            GeoPointData(1.0, 1.0),
            GeoPointData(1.0, 0.0)
        )
        val areaSqKm = GeoMath.sphericalPolygonAreaSqMeters(poly) / 1_000_000.0
        assertTrue("Expected ~12300 sq km, got $areaSqKm", areaSqKm in 12000.0..12600.0)
    }

    @Test
    fun parseCoordinateInput_validAndInvalid() {
        val valid = GeoMath.parseCoordinateInput("6.5244, 3.3792")
        assertNotNull(valid)
        assertEquals(6.5244, valid!!.latitude, 1e-4)
        assertEquals(3.3792, valid.longitude, 1e-4)
        assertNull(GeoMath.parseCoordinateInput("99.0, 3.0"))
        assertNull(GeoMath.parseCoordinateInput("Lagos Nigeria"))
    }

    @Test
    fun wmoAdvisories_flagsThunderstormAndHighWind() {
        val alerts = WmoCodeMapper.deriveAdvisories(
            weatherCode = 95,
            windSpeedKmh = 65.0,
            uvIndex = 3.0,
            rainProbability = 90,
            visibilityMeters = 5000.0
        )
        assertTrue(alerts.any { it.severity == WeatherAlertSeverity.SEVERE })
        assertTrue(alerts.any { it.title.contains("Wind") })
    }

    @Test
    fun sharedJourney_requiresUnanimousAgreement() {
        val partial = SharedJourneyItem(
            id = "j1",
            creatorUid = "u1",
            invitedUids = listOf("u1", "u2", "u3"),
            acceptedUids = listOf("u1", "u2"),
            declinedUids = emptyList(),
            memberNames = mapOf("u1" to "Ada", "u2" to "Tega", "u3" to "Sam"),
            status = SharedJourneyStatus.PROPOSED.name
        )
        assertFalse(partial.everyoneAgreed())
        assertEquals(listOf("Sam"), partial.awaitingNames())

        val unanimous = partial.copy(acceptedUids = listOf("u1", "u2", "u3"))
        assertTrue(unanimous.everyoneAgreed())
        assertTrue(unanimous.awaitingNames().isEmpty())

        val declined = unanimous.copy(declinedUids = listOf("u3"))
        assertFalse(declined.everyoneAgreed())
    }

    @Test
    fun groupConversation_titleAndUnreadCountResolveCorrectly() {
        val group = ConversationThread(
            id = "grp_1",
            memberUids = listOf("u1", "u2", "u3"),
            groupChat = true,
            groupName = "Weekend Roadtrip",
            memberNames = mapOf("u1" to "Ada", "u2" to "Tega", "u3" to "Sam"),
            unreadCounts = mapOf("u1" to 0L, "u2" to 4L, "u3" to 2L)
        )
        assertEquals("Weekend Roadtrip", group.threadTitle("u1"))
        assertEquals(4L, group.unreadFor("u2"))
        assertEquals("Sam", group.memberDisplayName("u3"))
    }

    @Test
    fun groupLiveLocationShare_tracksActiveExpiryAndGroupName() {
        val future = Timestamp(Date(System.currentTimeMillis() + 30 * 60_000L))
        val share = LiveLocationShare(
            ownerUid = "u1",
            activeSharing = true,
            sharedGroupId = "grp_1",
            sharedGroupName = "Weekend Roadtrip",
            expiresAt = future
        )
        assertTrue(share.isCurrentlyLive())
        assertEquals("Weekend Roadtrip", share.sharedGroupName)
    }

    @Test
    fun wmoCodeMapper_classifiesPrecipitationSnowStormAndFormatsMapSummary() {
        assertTrue(WmoCodeMapper.isPrecipitationCode(63))
        assertTrue(WmoCodeMapper.isPrecipitationCode(95))
        assertFalse(WmoCodeMapper.isPrecipitationCode(0))
        assertFalse(WmoCodeMapper.isPrecipitationCode(3))

        assertTrue(WmoCodeMapper.isSnowCode(73))
        assertTrue(WmoCodeMapper.isSnowCode(85))
        assertFalse(WmoCodeMapper.isSnowCode(61))

        assertTrue(WmoCodeMapper.isStormCode(95))
        assertTrue(WmoCodeMapper.isStormCode(99))
        assertFalse(WmoCodeMapper.isStormCode(80))

        assertEquals(
            "2.4mm • 85%",
            WmoCodeMapper.formatMapPrecipSummary(
                precipitationMm = 2.4,
                rainProbabilityPercent = 85,
                weatherCode = 63
            )
        )
        assertEquals(
            "Snow 60%",
            WmoCodeMapper.formatMapPrecipSummary(
                precipitationMm = 0.0,
                rainProbabilityPercent = 60,
                weatherCode = 71
            )
        )
        assertEquals(
            "Rain 15%",
            WmoCodeMapper.formatMapPrecipSummary(
                precipitationMm = 0.0,
                rainProbabilityPercent = 15,
                weatherCode = 0
            )
        )
        assertEquals("Open-Meteo Live", WeatherOverlayType.OPEN_METEO_LIVE.title)
    }

    @Test
    fun routeVoiceGuidanceEngine_monitorsOsrmGeometryAndSpeaksUpcomingTurns() {
        val spoken = mutableListOf<WebSpeechUtterance>()
        val fakeGateway = object : WebSpeechSynthesisGateway {
            private val _ready = MutableStateFlow(true)
            private val _last = MutableStateFlow<WebSpeechUtterance?>(null)
            override val isReady: StateFlow<Boolean> = _ready
            override val lastUtterance: StateFlow<WebSpeechUtterance?> = _last
            override fun speak(utterance: WebSpeechUtterance) {
                spoken.add(utterance)
                _last.value = utterance
            }
            override fun cancel() = Unit
            override fun shutdown() = Unit
        }
        val engine = RouteVoiceGuidanceEngine(fakeGateway)
        val start = GeoPointData(51.5000, -0.1200)
        val turnPoint = GeoPointData(51.5045, -0.1200) // ~500m north
        val destPoint = GeoPointData(51.5045, -0.1140) // ~416m east
        val route = RouteOption(
            id = "r1",
            summary = "Baker Street",
            mode = TravelMode.DRIVING,
            distanceMeters = 916.0,
            durationSeconds = 120.0,
            geometry = listOf(start, turnPoint, destPoint),
            steps = listOf(
                RouteStep("Head north on Main St", "Main St", 500.0, 60.0, "depart", null, start),
                RouteStep("Turn right onto Baker St", "Baker St", 416.0, 60.0, "turn", "right", turnPoint),
                RouteStep("Arrive at Baker St", "Baker St", 0.0, 0.0, "arrive", null, destPoint)
            ),
            waypoints = listOf(
                RouteWaypoint("Start", start),
                RouteWaypoint("Bakery", destPoint)
            )
        )

        val startMsg = engine.announceRouteStart(route, voiceEnabled = true)
        assertNotNull(startMsg)
        assertTrue(spoken.last().text.contains("Head north"))

        // Approach ~165m before turnPoint
        val approaching = GeoPointData(51.5030, -0.1200)
        val approachUpdate = engine.evaluatePosition(
            currentPoint = approaching,
            route = route,
            currentStepIndex = 0,
            useImperialUnits = false,
            voiceEnabled = true
        )
        assertFalse(approachUpdate.isOffRoute)
        val approachAlert = requireNotNull(approachUpdate.vocalAlert)
        assertTrue(approachAlert.contains("Turn right onto Baker St"))
        assertTrue(approachAlert.startsWith("In "))

        // Reach turnPoint (~11m away)
        val atTurn = GeoPointData(51.5044, -0.1200)
        val turnUpdate = engine.evaluatePosition(
            currentPoint = atTurn,
            route = route,
            currentStepIndex = approachUpdate.currentStepIndex,
            useImperialUnits = false,
            voiceEnabled = true
        )
        assertEquals(1, turnUpdate.currentStepIndex)
        assertEquals("Turn right onto Baker St", turnUpdate.vocalAlert)

        // Check Web Speech API JavaScript bridge generation
        val js = WebSpeechJsBridge.buildSpeechSynthesisScript(WebSpeechUtterance("Turn right onto \"Baker\" St"))
        assertTrue(js.contains("window.speechSynthesis.speak"))
        assertTrue(js.contains("SpeechSynthesisUtterance"))
    }

    @Test
    fun routeWeatherReport_hasWeatherWarningReflectsHazards() {
        val clearReport = RouteWeatherReport(
            routeId = "r_clear",
            overallStatus = RouteWeatherStatus.CLEAR,
            checkpoints = emptyList(),
            hazards = emptyList(),
            summaryMessage = "Clear"
        )
        assertFalse(clearReport.hasWeatherWarning)

        val hazardCp = RouteWeatherCheckpoint(
            checkpointLabel = "50% along route",
            point = GeoPointData(51.51, -0.12),
            fractionAlongRoute = 0.5,
            etaLabel = "14:30",
            weatherCode = 65,
            conditionTitle = "Heavy Rain",
            temperatureCelsius = 11.0,
            precipitationMm = 6.2,
            rainProbabilityPercent = 90,
            windSpeedKmh = 35.0,
            visibilityMeters = 2000.0,
            isUnfavorable = true,
            severity = WeatherAlertSeverity.SEVERE,
            hazardReason = "Heavy rain (6.2 mm/h)"
        )
        val warnReport = RouteWeatherReport(
            routeId = "r_warn",
            overallStatus = RouteWeatherStatus.UNFAVORABLE,
            checkpoints = listOf(hazardCp),
            hazards = listOf(hazardCp),
            summaryMessage = "Warning: Heavy rain detected"
        )
        assertTrue(warnReport.hasWeatherWarning)
    }
}
