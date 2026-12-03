package com.example.services

import android.content.Context
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.webkit.WebView
import com.example.domain.model.GeoMath
import com.example.domain.model.GeoPointData
import com.example.domain.model.RouteOption
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.lang.ref.WeakReference
import java.util.Locale

/**
 * Data contract mirroring the W3C Web Speech API `SpeechSynthesisUtterance`.
 */
data class WebSpeechUtterance(
    val text: String,
    val lang: String = Locale.getDefault().toLanguageTag(),
    val pitch: Float = 1.0f,
    val rate: Float = 1.0f,
    val volume: Float = 1.0f
)

/**
 * Abstraction for the Web Speech API `window.speechSynthesis` interface.
 * Backed natively by Android [TextToSpeech] for reliable background/offline voice
 * output while optionally forwarding `SpeechSynthesisUtterance` commands to a bound WebView.
 */
interface WebSpeechSynthesisGateway {
    val isReady: StateFlow<Boolean>
    val lastUtterance: StateFlow<WebSpeechUtterance?>
    fun speak(utterance: WebSpeechUtterance)
    fun cancel()
    fun shutdown()
}

object WebSpeechJsBridge {
    private fun escapeJsString(raw: String): String = buildString(raw.length + 4) {
        append('"')
        for (ch in raw) {
            when (ch) {
                '\\' -> append("\\\\")
                '"' -> append("\\\"")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                '\t' -> append("\\t")
                '\b' -> append("\\b")
                '\u000C' -> append("\\f")
                '<' -> append("\\u003C")
                '>' -> append("\\u003E")
                else -> append(ch)
            }
        }
        append('"')
    }

    fun buildSpeechSynthesisScript(utterance: WebSpeechUtterance): String {
        val quotedText = escapeJsString(utterance.text)
        val quotedLang = escapeJsString(utterance.lang)
        val pitch = utterance.pitch.coerceIn(0.1f, 2.0f)
        val rate = utterance.rate.coerceIn(0.1f, 10.0f)
        val volume = utterance.volume.coerceIn(0.0f, 1.0f)
        return """
            (function() {
              if (typeof window !== 'undefined' && 'speechSynthesis' in window && typeof SpeechSynthesisUtterance !== 'undefined') {
                window.speechSynthesis.cancel();
                var u = new SpeechSynthesisUtterance($quotedText);
                u.lang = $quotedLang;
                u.pitch = $pitch;
                u.rate = $rate;
                u.volume = $volume;
                window.speechSynthesis.speak(u);
                return true;
              }
              return false;
            })();
        """.trimIndent()
    }

    fun dispatchToWebView(webView: WebView, utterance: WebSpeechUtterance) {
        val script = buildSpeechSynthesisScript(utterance)
        webView.post {
            webView.evaluateJavascript(script, null)
        }
    }
}

class VoiceNavigator(context: Context) : TextToSpeech.OnInitListener, WebSpeechSynthesisGateway {
    private var tts: TextToSpeech? = TextToSpeech(context.applicationContext, this)
    private var webViewRef: WeakReference<WebView>? = null

    private val _isReady = MutableStateFlow(false)
    override val isReady: StateFlow<Boolean> = _isReady.asStateFlow()

    private val _lastUtterance = MutableStateFlow<WebSpeechUtterance?>(null)
    override val lastUtterance: StateFlow<WebSpeechUtterance?> = _lastUtterance.asStateFlow()

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            val res = tts?.setLanguage(Locale.getDefault())
            _isReady.value = res != TextToSpeech.LANG_MISSING_DATA && res != TextToSpeech.LANG_NOT_SUPPORTED
        }
    }

    fun attachWebSpeechHost(webView: WebView?) {
        webViewRef = webView?.let { WeakReference(it) }
    }

    fun speak(text: String) {
        if (text.isNotBlank()) {
            speak(WebSpeechUtterance(text = text))
        }
    }

    override fun speak(utterance: WebSpeechUtterance) {
        if (utterance.text.isBlank()) return
        _lastUtterance.value = utterance

        webViewRef?.get()?.let { wv ->
            WebSpeechJsBridge.dispatchToWebView(wv, utterance)
        }

        if (_isReady.value) {
            tts?.setPitch(utterance.pitch.coerceIn(0.5f, 2.0f))
            tts?.setSpeechRate(utterance.rate.coerceIn(0.5f, 2.5f))
            val params = Bundle().apply {
                putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, utterance.volume.coerceIn(0f, 1f))
            }
            tts?.speak(
                utterance.text,
                TextToSpeech.QUEUE_FLUSH,
                params,
                "tegas_nav_${System.currentTimeMillis()}"
            )
        }
    }

    override fun cancel() {
        webViewRef?.get()?.let { wv ->
            wv.post { wv.evaluateJavascript("if (window.speechSynthesis) window.speechSynthesis.cancel();", null) }
        }
        tts?.stop()
    }

    fun stop() = cancel()

    override fun shutdown() {
        cancel()
        webViewRef?.clear()
        webViewRef = null
        tts?.shutdown()
        tts = null
        _isReady.value = false
    }
}

data class RouteGuidanceMonitorUpdate(
    val currentStepIndex: Int,
    val distanceToNextTurnMeters: Double,
    val distanceFromRouteMeters: Double,
    val isOffRoute: Boolean,
    val hasArrived: Boolean,
    val vocalAlert: String?
)

/**
 * Monitors live GPS coordinates against OSRM route geometry & turn waypoints and dispatches
 * timely upcoming-turn and hazard vocal alerts through [WebSpeechSynthesisGateway].
 */
class RouteVoiceGuidanceEngine(
    private val gateway: WebSpeechSynthesisGateway
) {
    private val approachedStepIndices = mutableSetOf<Int>()
    private val executedStepIndices = mutableSetOf<Int>()
    private var arrivalAnnounced = false
    private var lastOffRouteAlertMs = 0L

    fun reset() {
        approachedStepIndices.clear()
        executedStepIndices.clear()
        arrivalAnnounced = false
        lastOffRouteAlertMs = 0L
    }

    fun announceRouteStart(route: RouteOption, voiceEnabled: Boolean): String? {
        reset()
        val firstStep = route.steps.firstOrNull() ?: return null
        val destLabel = route.waypoints.lastOrNull()?.label ?: "destination"
        val alert = "Starting navigation to $destLabel. ${firstStep.instruction}"
        executedStepIndices.add(0)
        if (voiceEnabled) {
            gateway.speak(WebSpeechUtterance(text = alert))
        }
        return alert
    }

    fun announceOffRoute(voiceEnabled: Boolean, nowMs: Long = System.currentTimeMillis()): String? {
        if (nowMs - lastOffRouteAlertMs < 12_000L) return null
        lastOffRouteAlertMs = nowMs
        val alert = "Off route. Recalculating route."
        if (voiceEnabled) {
            gateway.speak(WebSpeechUtterance(text = alert))
        }
        return alert
    }

    fun evaluatePosition(
        currentPoint: GeoPointData,
        route: RouteOption,
        currentStepIndex: Int,
        useImperialUnits: Boolean,
        voiceEnabled: Boolean
    ): RouteGuidanceMonitorUpdate {
        val distFromRoute = if (route.geometry.isNotEmpty()) {
            GeoMath.distanceToPolylineMeters(currentPoint, route.geometry)
        } else 0.0
        val isOffRoute = distFromRoute > 65.0

        val destPoint = route.waypoints.lastOrNull()?.point ?: route.geometry.lastOrNull() ?: currentPoint
        val destDist = GeoMath.haversineMeters(currentPoint, destPoint)
        val hasArrived = destDist <= 30.0

        val steps = route.steps
        var stepIdx = currentStepIndex.coerceIn(0, (steps.size - 1).coerceAtLeast(0))
        var vocalAlert: String? = null

        if (hasArrived && !arrivalAnnounced) {
            arrivalAnnounced = true
            val destLabel = route.waypoints.lastOrNull()?.label ?: "your destination"
            vocalAlert = "You have arrived at $destLabel."
            if (voiceEnabled) {
                gateway.speak(WebSpeechUtterance(text = vocalAlert))
            }
            return RouteGuidanceMonitorUpdate(
                currentStepIndex = (steps.lastIndex).coerceAtLeast(0),
                distanceToNextTurnMeters = destDist,
                distanceFromRouteMeters = distFromRoute,
                isOffRoute = isOffRoute,
                hasArrived = true,
                vocalAlert = vocalAlert
            )
        }

        if (steps.isNotEmpty() && stepIdx < steps.lastIndex) {
            // Check upcoming steps ahead along the OSRM geometry in case a short segment passed rapidly
            val searchLimit = (stepIdx + 3).coerceAtMost(steps.lastIndex)
            for (candidateIdx in (stepIdx + 1)..searchLimit) {
                val dCandidate = GeoMath.haversineMeters(currentPoint, steps[candidateIdx].location)
                if (dCandidate <= 45.0) {
                    stepIdx = candidateIdx
                }
            }

            if (stepIdx !in executedStepIndices) {
                executedStepIndices.add(stepIdx)
                vocalAlert = steps[stepIdx].instruction
            } else if (stepIdx < steps.lastIndex) {
                val upcomingIdx = stepIdx + 1
                val distToUpcoming = GeoMath.haversineMeters(currentPoint, steps[upcomingIdx].location)
                if (distToUpcoming in 45.0..250.0 && upcomingIdx !in approachedStepIndices) {
                    approachedStepIndices.add(upcomingIdx)
                    val formattedDist = GeoMath.formatDistance(distToUpcoming, useImperialUnits)
                    vocalAlert = "In $formattedDist, ${steps[upcomingIdx].instruction}"
                }
            }
        }

        val nextTurnDist = if (steps.isNotEmpty() && stepIdx < steps.lastIndex) {
            GeoMath.haversineMeters(currentPoint, steps[stepIdx + 1].location)
        } else {
            destDist
        }

        if (vocalAlert != null && voiceEnabled) {
            gateway.speak(WebSpeechUtterance(text = vocalAlert))
        }

        return RouteGuidanceMonitorUpdate(
            currentStepIndex = stepIdx,
            distanceToNextTurnMeters = nextTurnDist,
            distanceFromRouteMeters = distFromRoute,
            isOffRoute = isOffRoute,
            hasArrived = hasArrived,
            vocalAlert = vocalAlert
        )
    }
}
