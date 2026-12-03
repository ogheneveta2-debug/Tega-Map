package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ForkLeft
import androidx.compose.material.icons.rounded.ForkRight
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.Merge
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RotateRight
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Straight
import androidx.compose.material.icons.rounded.TurnLeft
import androidx.compose.material.icons.rounded.TurnRight
import androidx.compose.material.icons.rounded.TurnSharpLeft
import androidx.compose.material.icons.rounded.TurnSharpRight
import androidx.compose.material.icons.rounded.TurnSlightLeft
import androidx.compose.material.icons.rounded.TurnSlightRight
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.model.GeoMath
import com.example.domain.model.RouteStep
import com.example.ui.viewmodel.TegasMapUiState

object NavigationManeuverUtils {

    fun resolveManeuverIcon(type: String, modifier: String?): ImageVector {
        val t = type.lowercase()
        val m = modifier?.lowercase().orEmpty()

        if (t == "arrive") return Icons.Rounded.Place
        if (m.contains("uturn")) return Icons.Rounded.Refresh
        if (m.contains("sharp")) {
            return if (m.contains("left")) Icons.Rounded.TurnSharpLeft else Icons.Rounded.TurnSharpRight
        }
        if (m.contains("slight")) {
            return if (m.contains("left")) Icons.Rounded.TurnSlightLeft else Icons.Rounded.TurnSlightRight
        }
        if (m.contains("left")) return Icons.Rounded.TurnLeft
        if (m.contains("right")) return Icons.Rounded.TurnRight
        if (t.contains("roundabout") || t.contains("rotary")) return Icons.Rounded.RotateRight
        if (t.contains("merge")) return Icons.Rounded.Merge
        if (t.contains("fork")) {
            return if (m.contains("left")) Icons.Rounded.ForkLeft else Icons.Rounded.ForkRight
        }
        return Icons.Rounded.Straight
    }

    fun formatNextPrompt(
        step: RouteStep?,
        distanceMeters: Double,
        useImperial: Boolean,
        destinationLabel: String
    ): String {
        if (step == null) return "Follow route to $destinationLabel"
        val distStr = GeoMath.formatDistance(distanceMeters, useImperial)
        return if (step.maneuverType.equals("arrive", ignoreCase = true)) {
            "In $distStr, arrive at $destinationLabel"
        } else {
            "In $distStr, ${step.instruction.replaceFirstChar { it.lowercase() }}"
        }
    }
}

/**
 * A persistent interactive Mini Navigator bar that floats cleanly above the
 * bottom navigation bar when navigating while the user browses other sections
 * (Explore, Friends, Chat, Weather, Saved, Tools, Profile).
 */
@Composable
fun PersistentMiniNavigatorBar(
    state: TegasMapUiState,
    onOpenMap: () -> Unit,
    onExitNavigation: () -> Unit,
    modifier: Modifier = Modifier
) {
    val route = state.activeRoute ?: return
    val nav = state.navigationState
    val currentStep = route.steps.getOrNull(nav.currentStepIndex)
    val destName = route.waypoints.lastOrNull()?.label ?: "Destination"
    val useImperial = state.settings.useImperialUnits

    val maneuverIcon = NavigationManeuverUtils.resolveManeuverIcon(
        currentStep?.maneuverType ?: "continue",
        currentStep?.maneuverModifier
    )
    val distToTurn = GeoMath.formatDistance(nav.distanceToNextManeuverMeters, useImperial)
    val speedText = GeoMath.formatSpeed(nav.currentSpeedMps, useImperial)
    val remainingTime = GeoMath.formatDuration(nav.remainingDurationSeconds)
    val remainingDist = GeoMath.formatDistance(nav.remainingDistanceMeters, useImperial)
    val eta = GeoMath.computeEta(nav.remainingDurationSeconds)

    Card(
        shape = RoundedCornerShape(22.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 8.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
        ),
        modifier = modifier
            .fillMaxWidth()
            .testTag("persistent_mini_navigator_bar")
    ) {
        Column(
            modifier = Modifier
                .clickable(onClick = onOpenMap)
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Maneuver Icon badge
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.primary,
                    shadowElevation = 2.dp,
                    modifier = Modifier.size(44.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = maneuverIcon,
                            contentDescription = "Next turn",
                            tint = Color.White,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.width(12.dp))

                // Turn instruction & destination
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = distToTurn,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = currentStep?.instruction ?: "Continue along route",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Text(
                        text = "To: $destName • ETA $eta • $remainingTime ($remainingDist)",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(modifier = Modifier.width(8.dp))

                // Live Speed pill
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.padding(end = 4.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.Speed, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(3.dp))
                        Text(speedText, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                    }
                }

                // Quick Action buttons
                FilledTonalButton(
                    onClick = onOpenMap,
                    modifier = Modifier.size(width = 68.dp, height = 34.dp)
                ) {
                    Text("Map", style = MaterialTheme.typography.labelMedium)
                }

                IconButton(
                    onClick = onExitNavigation,
                    modifier = Modifier.size(34.dp)
                ) {
                    Icon(
                        Icons.Rounded.Close,
                        contentDescription = "End navigation",
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            // Route progress track
            LinearProgressIndicator(
                progress = { nav.progressFraction },
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.5.dp)
                    .clip(CircleShape)
            )
        }
    }
}

/**
 * Enhanced Picture-in-Picture Mini Navigator Bar with rich telemetry.
 */
@Composable
fun MiniNavigatorPipBar(state: TegasMapUiState) {
    val route = state.activeRoute
    val nav = state.navigationState
    val currentStep = route?.steps?.getOrNull(nav.currentStepIndex)
    val useImperial = state.settings.useImperialUnits
    val destName = route?.waypoints?.lastOrNull()?.label ?: "Destination"

    val maneuverIcon = NavigationManeuverUtils.resolveManeuverIcon(
        currentStep?.maneuverType ?: "continue",
        currentStep?.maneuverModifier
    )
    val distToTurn = GeoMath.formatDistance(nav.distanceToNextManeuverMeters, useImperial)
    val speedText = GeoMath.formatSpeed(nav.currentSpeedMps, useImperial)
    val remainingTime = GeoMath.formatDuration(nav.remainingDurationSeconds)
    val remainingDist = GeoMath.formatDistance(nav.remainingDistanceMeters, useImperial)
    val eta = GeoMath.computeEta(nav.remainingDurationSeconds)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.horizontalGradient(
                    listOf(
                        Color(0xFF007B83),
                        Color(0xFF0284C7)
                    )
                )
            )
            .padding(8.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = Color.White.copy(alpha = 0.22f),
                    modifier = Modifier.size(36.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = maneuverIcon,
                            contentDescription = "Next maneuver",
                            tint = Color.White,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = distToTurn,
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = speedText,
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.88f),
                            maxLines = 1
                        )
                    }
                    Text(
                        text = currentStep?.instruction ?: "Follow route to $destName",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.95f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            LinearProgressIndicator(
                progress = { nav.progressFraction },
                color = Color.White,
                trackColor = Color.White.copy(alpha = 0.28f),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(CircleShape)
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "$remainingTime left • ETA $eta",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1
                )
                Text(
                    text = remainingDist,
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.9f),
                    maxLines = 1
                )
            }
        }
    }
}
