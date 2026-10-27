package dev.trainingplus.feature.gps

import androidx.annotation.DrawableRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.trainingplus.core.designsystem.LocalOpenTrainingAppearance
import dev.trainingplus.core.designsystem.homeDesignColors
import dev.trainingplus.core.domain.DistanceFormat
import dev.trainingplus.core.domain.TrackingRules
import dev.trainingplus.core.model.LibraryWorkout
import dev.trainingplus.core.designsystem.R as BrandR

/** Rows of GPS library sessions are emitted in small chunks so the lazy list stays lazy. */
internal const val SESSION_CHUNK = 6

internal fun sessionSubtitle(
    workout: LibraryWorkout,
    spanish: Boolean,
): String {
    val distance =
        workout.blocks.filter { it.autoFillFromGps || workout.gpsTracking }
            .flatMap { it.items }.mapNotNull { it.distanceM }.maxOrNull()
    return distance?.let { "GPS · ${DistanceFormat.display(it, spanish)}" } ?: "GPS"
}

/** Sport icon for a live activity or GPS-capable library session, chosen from its stable IDs only. */
@DrawableRes
internal fun liveSportIcon(activity: LibraryWorkout): Int {
    val movements = activity.blocks.flatMap { block -> block.items.map { it.movement } }
    return when {
        activity.id == "live-trail-run" || "outdoor-trail-run" in movements -> BrandR.drawable.ic_sport_trail
        activity.id == "live-hike" || "outdoor-hike" in movements -> BrandR.drawable.ic_sport_hike
        activity.id == "live-walk" || "outdoor-walk" in movements -> BrandR.drawable.ic_sport_walk
        activity.id == "live-bike" || movements.any { it == "outdoor-bike" || it.startsWith("bike") || it.contains("cycl") } ->
            BrandR.drawable.ic_sport_bike
        activity.id == "live-free-run" || movements.any { it == "run" || it.contains("run") || it.contains("sprint") } ->
            BrandR.drawable.ic_sport_run
        else -> BrandR.drawable.ic_track_live
    }
}

/** Card-style sport buttons in a two-column grid (one column for very large text). */
@Composable
internal fun LiveSportGrid(
    activities: List<LibraryWorkout>,
    spanish: Boolean,
    subtitle: (LibraryWorkout) -> String?,
    choose: (LibraryWorkout) -> Unit,
) {
    val largeText = LocalDensity.current.fontScale * LocalOpenTrainingAppearance.current.textScale.factor >= 1.5f
    val columns = if (largeText) 1 else 2
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        activities.chunked(columns).forEach { row ->
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { activity ->
                    LiveSportCard(
                        label = TrackingRules.activityName(activity, spanish),
                        subtitle = subtitle(activity),
                        icon = liveSportIcon(activity),
                        onClick = { choose(activity) },
                        modifier = Modifier.weight(1f).fillMaxHeight().testTag("live-activity-${activity.id}"),
                    )
                }
                repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun LiveSportCard(
    label: String,
    subtitle: String?,
    @DrawableRes icon: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = homeDesignColors
    Surface(
        onClick = onClick,
        modifier = modifier.heightIn(min = 104.dp),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, colors.line),
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(
                Modifier.size(40.dp).background(colors.emberSoft, RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(painterResource(icon), null, Modifier.size(22.dp), tint = colors.emberInk)
            }
            Text(
                label,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
            )
            subtitle?.let {
                Text(it, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall, color = colors.muted)
            }
        }
    }
}
