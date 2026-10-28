package dev.trainingplus.feature.share

import android.content.Context
import dev.trainingplus.core.domain.ContentLocalization
import dev.trainingplus.core.domain.DistanceFormat
import dev.trainingplus.core.domain.ScoreFormatter
import dev.trainingplus.core.model.AppLanguage
import dev.trainingplus.core.model.PerformedScore
import dev.trainingplus.core.model.TrainingResult
import kotlin.math.ceil

internal fun healthShareCard(
    context: Context,
    result: TrainingResult,
    pounds: Boolean,
    spanish: Boolean,
): ShareCardData {
    require(result.isHealthConnect)
    val resources = shareResources(context, spanish)
    val locale = resources.configuration.locales[0]
    val language = AppLanguage.fromTag(locale.toLanguageTag())
    val source = result.healthConnect
    val distanceTime = result.blocks.singleOrNull()?.score as? PerformedScore.DistanceTime
    val seconds =
        result.performedDurationSec
            ?: distanceTime?.seconds
            ?: (result.blocks.singleOrNull()?.score as? PerformedScore.Time)?.seconds
    val stats =
        buildList {
            distanceTime?.metres?.takeIf { it.isFinite() && it > 0 }?.let {
                add(CardStat(resources.getString(R.string.studio_distance), DistanceFormat.display(it, language)))
            }
            seconds?.let { add(CardStat(resources.getString(R.string.studio_elapsed), duration(it))) }
            if (distanceTime != null && distanceTime.metres.isFinite() && distanceTime.metres > 0 && distanceTime.seconds > 0) {
                add(
                    CardStat(
                        resources.getString(R.string.studio_pace),
                        duration(ceil(distanceTime.seconds * 1000.0 / distanceTime.metres).toLong()) + " /km",
                    ),
                )
            }
            source?.averageHeartRate?.let { add(CardStat(resources.getString(R.string.studio_average_hr), "$it bpm")) }
            source?.maximumHeartRate?.let { add(CardStat(resources.getString(R.string.studio_maximum_hr), "$it bpm")) }
            source?.activeKilocalories?.let {
                add(CardStat(resources.getString(R.string.studio_active_calories), String.format(locale, "%.0f kcal", it)))
            }
            source?.steps?.let { add(CardStat(resources.getString(R.string.studio_steps), String.format(locale, "%,d", it))) }
        }
    val attribution = resources.getString(R.string.studio_health_source, source?.name?.takeIf { it.isNotBlank() } ?: "Health Connect")
    return ShareCardData(
        title = ContentLocalization.workout(result.workout, language).name,
        date = result.date,
        score =
            distanceTime?.metres?.takeIf { it.isFinite() && it > 0 }?.let { DistanceFormat.display(it, language) }
                ?: seconds?.let(::duration)
                ?: ScoreFormatter.session(result, pounds, language),
        supporting = attribution,
        rows = stats.map { CardRow(it.label, it.value) },
        stats = stats,
        healthSource = attribution,
    )
}
