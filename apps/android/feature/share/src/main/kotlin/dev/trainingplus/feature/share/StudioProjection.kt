package dev.trainingplus.feature.share

import android.content.Context
import dev.trainingplus.core.domain.ContentLocalization
import dev.trainingplus.core.domain.DistanceFormat
import dev.trainingplus.core.domain.ScoreFormatter
import dev.trainingplus.core.domain.ScoreRules
import dev.trainingplus.core.model.AppLanguage
import dev.trainingplus.core.model.PerformedScore
import dev.trainingplus.core.model.TrainingResult
import java.time.Instant
import java.time.ZoneId

internal data class StudioSource(val sessionId: String? = null, val trackId: String? = null, val workoutName: String)

internal data class StudioLoaded(val card: ShareCardData, val zones: List<PrivacyZone>, val choices: StudioChoices)

/** Blocking read also used by exports, so an old preview can never bypass a changed privacy zone. */
internal fun loadStudio(
    context: Context,
    source: StudioSource,
    pounds: Boolean,
    spanish: Boolean,
): StudioLoaded =
    ShareStore(context).use { store ->
        val history = if (source.sessionId != null) store.results() else emptyList()
        val result = source.sessionId?.let { id -> requireNotNull(history.find { it.id == id }) { "Result unavailable" } }
        if (result?.isHealthConnect == true) {
            return@use StudioLoaded(
                healthShareCard(context, result, pounds, spanish),
                emptyList(),
                store.choices(false),
            )
        }
        val track = (source.trackId ?: result?.trackId)?.let(store::track)
        if (result == null) require(track != null && track.status == "FINISHED") { "Only finished recorded activities can be shared" }
        val gps = track != null && track.status == "FINISHED"
        val zones = store.privacyZones()
        val recordedPoints = if (gps) store.route(requireNotNull(track).id) else emptyList()
        val route = if (gps) RoutePrivacy.trim(recordedPoints, zones = zones) else emptyList()
        val resources = shareResources(context, spanish)
        val locale = resources.configuration.locales[0]
        val language = AppLanguage.fromTag(locale.toLanguageTag())
        val displayWorkout = result?.workout?.let { ContentLocalization.workout(it, language) }
        val stats =
            if (gps) {
                val recorded = requireNotNull(track)
                val moving = recorded.movingMs
                val pace =
                    if (moving != null && recorded.distanceM > 0) {
                        duration(
                            (moving / recorded.distanceM).toLong(),
                        )
                    } else {
                        resources.getString(R.string.studio_unknown)
                    }
                listOf(
                    CardStat(resources.getString(R.string.studio_distance), DistanceFormat.display(recorded.distanceM, language)),
                    CardStat(
                        resources.getString(if (moving == null) R.string.studio_elapsed else R.string.studio_moving),
                        duration((moving ?: recorded.elapsedMs) / 1000),
                    ),
                    CardStat(resources.getString(R.string.studio_pace), if (moving == null) pace else "$pace /km"),
                )
            } else {
                listOfNotNull(
                    CardStat(resources.getString(R.string.studio_score), ScoreFormatter.session(requireNotNull(result), pounds, language)),
                    CardStat(resources.getString(R.string.studio_blocks), result.blocks.size.toString()),
                    division(result, resources.getString(R.string.studio_scaled)).takeIf { it.isNotEmpty() }?.let {
                        CardStat(resources.getString(R.string.studio_division), it)
                    },
                )
            }
        val prBlocks =
            result?.let { current ->
                current.blocks.indices.filter {
                    runCatching {
                        ScoreRules.isPr(
                            current,
                            it,
                            history.filterNot {
                                    previous ->
                                previous.isHealthConnect
                            },
                        )
                    }.getOrDefault(false)
                }
            }.orEmpty()
        val rows =
            result?.let {
                val formatted = ScoreFormatter.blocks(it, pounds, language)
                it.blocks.flatMapIndexed { index, performed ->
                    val block = requireNotNull(displayWorkout).blocks[index]
                    if (performed.performedSets.isNotEmpty()) {
                        return@flatMapIndexed performed.performedSets.mapIndexed { setIndex, set ->
                            CardRow(
                                "${block.label ?: (index + 1).toString()} #${setIndex + 1}",
                                ScoreFormatter.performedSet(set, pounds, language),
                                resources.getString(R.string.studio_actual),
                            )
                        }
                    }
                    listOf(
                        CardRow(
                            block.label ?: resources.getString(R.string.share_result_block, index + 1),
                            formatted.getOrElse(index) { "" },
                            resources.getString(R.string.studio_actual) + " · " + performed.modifications,
                        ),
                    ) +
                        block.items.map { item ->
                            val load = item.rxLoadKg?.let { loads -> if (it.profile.rxSex.name == "FEMALE") loads.female else loads.male }
                            val loadText =
                                load?.let { kg ->
                                    if (pounds) {
                                        String.format(locale, "%.1f lb", kg * 2.2046226218)
                                    } else {
                                        String.format(locale, "%.1f kg", kg)
                                    }
                                }
                            CardRow(
                                item.movement,
                                listOfNotNull(
                                    item.reps?.toString(),
                                    item.distanceM?.let {
                                            metres ->
                                        "$metres m"
                                    },
                                    item.calories?.let { calories -> "$calories cal" }, loadText,
                                ).joinToString(" · "),
                                resources.getString(R.string.studio_prescribed),
                            )
                        }
                } + CardRow(resources.getString(R.string.studio_total), ScoreFormatter.session(it, pounds, language)) +
                    if (prBlocks.isEmpty()) {
                        emptyList()
                    } else {
                        listOf(
                            CardRow(
                                "PR",
                                resources.getString(
                                    R.string.studio_pr_list,
                                    prBlocks.joinToString(", ") { index -> (index + 1).toString() },
                                ),
                            ),
                        )
                    }
            }.orEmpty()
        val splits =
            result?.blocks?.flatMapIndexed { block, value ->
                (value.score as? PerformedScore.RoundTimes)?.seconds?.mapIndexed { index, seconds ->
                    CardSplit("${block + 1}.${index + 1}", seconds.toDouble())
                }.orEmpty()
            }.orEmpty().ifEmpty { measuredKilometreSplits(listOf(recordedPoints)) }
        val ascent = RouteElevation.recordedGain(recordedPoints)
        val supporting =
            if (gps) {
                resources.getString(R.string.studio_elapsed) + " " + duration(requireNotNull(track).elapsedMs / 1000) +
                    " · " +
                    if (ascent == null) {
                        resources.getString(R.string.studio_elevation_unknown)
                    } else {
                        resources.getString(R.string.studio_ascent, ascent.toLong())
                    }
            } else {
                division(requireNotNull(result), resources.getString(R.string.studio_scaled))
            }
        StudioLoaded(
            ShareCardData(
                title = track?.title?.takeIf(String::isNotBlank) ?: displayWorkout?.name ?: source.workoutName,
                date = result?.date ?: requireNotNull(track).let { recordedTrackDate(it.startedAt, it.zoneId) },
                score = if (result != null) ScoreFormatter.session(result, pounds, language) else stats.first().value,
                supporting = supporting,
                rows = rows,
                splits = splits,
                stats = stats,
                route = route,
                gps = gps,
                personalRecord = prBlocks.isNotEmpty(),
                notes = track?.notes?.takeIf(String::isNotBlank) ?: result?.notes.orEmpty(),
                clubProvenance = result?.clubProvenance,
                basemap = if (gps && route.isNotEmpty()) RouteBasemapStore(context).frozen(requireNotNull(track).id, route) else null,
            ),
            zones,
            store.choices(gps),
        )
    }

internal fun recordedTrackDate(
    startedAt: Long,
    zoneId: String?,
): String = Instant.ofEpochMilli(startedAt).atZone(ZoneId.of(zoneId ?: "UTC")).toLocalDate().toString()

internal fun division(
    result: TrainingResult,
    scaledLabel: String,
): String =
    if (!dev.trainingplus.core.domain.WorkoutPresentation.usesRx(result.workout)) {
        ""
    } else {
        result.blocks.map {
            when (it.division.name) {
                "RX_PLUS" -> "Rx+"
                "SCALED" -> scaledLabel
                else -> "Rx"
            }
        }.distinct().joinToString(" · ")
    }

/** Complete kilometres in supplied recorded segments; never interpolate across pauses or gaps. */
fun measuredKilometreSplits(route: List<List<RoutePoint>>): List<CardSplit> {
    val points =
        route.flatten().map {
            dev.trainingplus.core.domain.GpsProgressPoint(it.sequence, it.segment, it.elapsedNanos, it.distanceM, it.movingMs)
        }
    return dev.trainingplus.core.domain.GpsSplits.calculate(points).filter { it.complete }.map {
        CardSplit("${it.number} km", it.movingMs / 1000.0)
    }
}
