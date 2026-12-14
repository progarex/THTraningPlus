package dev.trainingplus.core.domain

import dev.trainingplus.core.model.CatalogMovement
import dev.trainingplus.core.model.ClubProvenance
import dev.trainingplus.core.model.Enrollment
import dev.trainingplus.core.model.LibraryWorkout
import dev.trainingplus.core.model.LocalProfile
import dev.trainingplus.core.model.Prescription
import dev.trainingplus.core.model.Program
import dev.trainingplus.core.model.ProgramDiscipline
import dev.trainingplus.core.model.ProgramLevel
import dev.trainingplus.core.model.ProgramScheduleMode
import dev.trainingplus.core.model.ProgramSession
import dev.trainingplus.core.model.ProgramSource
import dev.trainingplus.core.model.ProgramTarget
import dev.trainingplus.core.model.RelativeLoad
import dev.trainingplus.core.model.RxLoad
import dev.trainingplus.core.model.ScoreType
import dev.trainingplus.core.model.SessionCompletion
import dev.trainingplus.core.model.SessionCompletionStatus
import dev.trainingplus.core.model.TrainingResult
import dev.trainingplus.core.model.WorkoutBlock
import dev.trainingplus.core.model.WorkoutFormat
import dev.trainingplus.core.model.isHealthConnect
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.jsonPrimitive
import java.time.DayOfWeek

/*
 * OpenTraining+ exchange format, schema 1 or 2 (confirmed strength sets), 3 (structured program scheduling),
 * 4 (per-set notes) or 5 (user-created movements). The JSON Schema in
 * app/src/main/assets/schema/opentraining.schema.json documents the same contract for backups, sharing and AI agents.
 */

const val EXCHANGE_FORMAT = "opentraining"
const val EXCHANGE_SCHEMA_VERSION = 1
private const val EXCHANGE_MAX_SCHEMA_VERSION = 5

/** A user-facing import/export failure; [message] is safe to show as plain text. */
class ExchangeException(message: String) : IllegalArgumentException(message)

@Serializable
data class ExchangeApp(val id: String = "", val version: String = "")

@Serializable
data class ExchangeMetadata(
    val reviewed: Boolean? = null,
    val source: String? = null,
    val title: String? = null,
)

@Serializable
data class ExchangeMovement(
    /** Catalogue key, e.g. "pull_up". Preferred. */
    val movement: String? = null,
    /** Free movement name, resolved against English/Spanish catalogue names when [movement] is missing. */
    val name: String? = null,
    val reps: Int? = null,
    val distanceM: Double? = null,
    val calories: Int? = null,
    val durationSec: Int? = null,
    /** Shorthand: same load for every athlete. */
    val loadKg: Double? = null,
    val rxLoadKg: RxLoad? = null,
    val rxBoxCm: RxLoad? = null,
    val relativeLoad: RelativeLoad? = null,
    val note: String? = null,
)

@Serializable
data class ExchangeBlock(
    val format: WorkoutFormat,
    val scoreType: ScoreType? = null,
    val items: List<ExchangeMovement> = emptyList(),
    val rounds: Int? = null,
    val repScheme: List<Int>? = null,
    val timeCapSec: Int? = null,
    val durationSec: Int? = null,
    val intervalSec: Int? = null,
    val restBetweenRoundsSec: Int? = null,
    val splitsOptional: Boolean = false,
    val autoFillFromGps: Boolean = false,
    val label: String? = null,
    val note: String? = null,
    val freeform: Boolean = false,
    @OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
    @kotlinx.serialization.EncodeDefault(kotlinx.serialization.EncodeDefault.Mode.NEVER)
    val recordActualSets: Boolean = false,
)

@Serializable
data class ExchangeWorkout(
    val id: String,
    val name: String,
    val category: String? = null,
    val description: String? = null,
    val tags: List<String> = emptyList(),
    val blocks: List<ExchangeBlock> = emptyList(),
    // Single-block shorthand, used when [blocks] is empty.
    val type: WorkoutFormat? = null,
    val scoreType: ScoreType? = null,
    val timeCapSec: Int? = null,
    val durationSec: Int? = null,
    val rounds: Int? = null,
    val movements: List<ExchangeMovement> = emptyList(),
    val benchmarkKey: String? = null,
    val optionalVestKg: RxLoad? = null,
    val gpsTracking: Boolean = false,
    val clubProvenance: ClubProvenance? = null,
)

@Serializable
data class ExchangeSession(
    val id: String? = null,
    val week: Int,
    val index: Int,
    val workoutId: String? = null,
    val title: String? = null,
    val notes: String? = null,
    /** MONDAY … SUNDAY. */
    val suggestedDayOfWeek: String? = null,
    val targets: List<ProgramTarget>? = null,
)

@Serializable
data class ExchangeProgram(
    val id: String,
    val name: String,
    val description: String = "",
    val discipline: ProgramDiscipline = ProgramDiscipline.OTHER,
    val level: ProgramLevel = ProgramLevel.BEGINNER,
    val weeks: Int,
    val sessionsPerWeek: Int,
    val sessions: List<ExchangeSession> = emptyList(),
    val reviewed: Boolean? = null,
    val scheduleMode: ProgramScheduleMode? = null,
    val restDaysBetweenSessions: Int? = null,
    val targets: List<ProgramTarget>? = null,
    val draft: Boolean? = null,
)

@Serializable
data class ExchangeContents(
    val workouts: List<ExchangeWorkout> = emptyList(),
    val programs: List<ExchangeProgram> = emptyList(),
    val results: List<TrainingResult> = emptyList(),
    val enrollments: List<Enrollment> = emptyList(),
    val sessionCompletions: List<SessionCompletion> = emptyList(),
    val profile: LocalProfile? = null,
    val settings: JsonObject? = null,
    /**
     * User-created movements (`user-…` keys) the file's workouts and results may reference. Optional and omitted when
     * empty, so files without custom movements are unchanged; missing ones are added to the catalogue on import.
     */
    @OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
    @kotlinx.serialization.EncodeDefault(kotlinx.serialization.EncodeDefault.Mode.NEVER)
    val movements: List<CatalogMovement> = emptyList(),
)

@Serializable
data class ExchangeEnvelope(
    val format: String = EXCHANGE_FORMAT,
    val schemaVersion: Int = EXCHANGE_SCHEMA_VERSION,
    val exportedAt: String? = null,
    val app: ExchangeApp? = null,
    val metadata: ExchangeMetadata? = null,
    val contents: ExchangeContents = ExchangeContents(),
)

object ExchangeLimits {
    const val MAX_BYTES = 5 * 1024 * 1024
    const val MAX_WORKOUTS = 200
    const val MAX_PROGRAMS = 20
    const val MAX_RESULTS = 10_000
    const val MAX_MOVEMENTS = 500
    const val MAX_BLOCKS = 20
    const val MAX_ITEMS = 50
    const val MAX_TAGS = 20
    const val WORKOUT_NAME = 100
    const val DESCRIPTION = 30_000
    const val TEXT = 500
}

val ExchangeJson =
    Json {
        ignoreUnknownKeys = true
        explicitNulls = false
        encodeDefaults = true
        prettyPrint = true
    }

object ExchangeText {
    /** Removes control characters (keeping new lines and tabs) so payload text is always inert plain text. */
    fun clean(
        value: String?,
        max: Int,
    ): String? =
        value?.replace(Regex("[\\p{Cc}&&[^\\n\\t]]"), "")?.replace(Regex("[\\u200B-\\u200F\\u202A-\\u202E\\u2066-\\u2069]"), "")
            ?.trim()?.take(max)?.takeIf { it.isNotEmpty() }

    /**
     * Lenient reader for files, shares and pastes: accepts a bare envelope, JSON wrapped in prose or Markdown fences,
     * `{"workouts": […]}` / `{"contents": …}` or a single workout/program object.
     */
    fun parse(text: String): ExchangeEnvelope {
        if (text.length > ExchangeLimits.MAX_BYTES) throw ExchangeException("This file is larger than 5 MB.")
        val objects = topLevelObjects(text)
        if (objects.isEmpty()) throw ExchangeException("No OpenTraining+ data was found. Make sure the text contains the JSON object.")
        val chosen =
            objects.firstOrNull { (it["format"] as? JsonPrimitive)?.content == EXCHANGE_FORMAT }
                ?: objects.firstOrNull { o -> listOf("contents", "workouts", "programs").any { it in o } || looksLikeItem(o) }
                ?: throw ExchangeException("No OpenTraining+ data was found. Make sure the text contains the JSON object.")
        return decode(wrap(chosen))
    }

    private fun looksLikeItem(o: JsonObject) = "name" in o && ("sessions" in o || "blocks" in o || "movements" in o)

    private fun wrap(o: JsonObject): JsonObject =
        when {
            "format" in o || "contents" in o -> o
            "workouts" in o || "programs" in o -> buildJsonObject { put("contents", o) }
            "sessions" in o ->
                buildJsonObject {
                    put(
                        "contents",
                        buildJsonObject { put("programs", kotlinx.serialization.json.JsonArray(listOf(o))) },
                    )
                }
            else ->
                buildJsonObject {
                    put(
                        "contents",
                        buildJsonObject { put("workouts", kotlinx.serialization.json.JsonArray(listOf(o))) },
                    )
                }
        }

    fun decode(element: JsonObject): ExchangeEnvelope {
        val format = (element["format"] as? JsonPrimitive)?.content ?: EXCHANGE_FORMAT
        if (format != EXCHANGE_FORMAT) throw ExchangeException("This isn't an OpenTraining+ file (format \"${clean(format, 40)}\").")
        val version =
            element["schemaVersion"]?.let { runCatching { it.jsonPrimitive.content.toInt() }.getOrNull() }
                ?: EXCHANGE_SCHEMA_VERSION
        if (version > EXCHANGE_MAX_SCHEMA_VERSION) {
            throw ExchangeException(
                "This file was made by a newer version of OpenTraining+ (schema $version). Update the app to import it.",
            )
        }
        if (version < 1) throw ExchangeException("Unsupported file version $version.")
        return try {
            ExchangeJson.decodeFromJsonElement<ExchangeEnvelope>(element)
        } catch (error: SerializationException) {
            throw ExchangeException("The data doesn't match the OpenTraining+ format: ${clean(error.message, 300)}")
        } catch (error: IllegalArgumentException) {
            throw ExchangeException("The data contains invalid values: ${clean(error.message, 300)}")
        }
    }

    /** Finds top-level JSON objects in arbitrary text in one pass, tracking strings only inside braces. */
    private fun topLevelObjects(text: String): List<JsonObject> {
        val found = mutableListOf<JsonObject>()
        var depth = 0
        var start = -1
        var inString = false
        var escaped = false
        for (i in text.indices) {
            val c = text[i]
            if (depth > 0 && inString) {
                when {
                    escaped -> escaped = false
                    c == '\\' -> escaped = true
                    c == '"' -> inString = false
                }
                continue
            }
            when (c) {
                '"' -> if (depth > 0) inString = true
                '{' -> {
                    if (depth == 0) start = i
                    depth++
                }
                '}' ->
                    if (depth > 0) {
                        depth--
                        if (depth == 0) {
                            runCatching {
                                Json.parseToJsonElement(
                                    text.substring(start, i + 1),
                                ) as? JsonObject
                            }.getOrNull()?.let(found::add)
                            if (found.size >= 20) return found
                        }
                    }
            }
        }
        return found
    }
}

/** Resolves catalogue keys and free movement names (English or Spanish, plural, hyphens) to catalogue keys. */
class MovementResolver(catalog: Collection<CatalogMovement>) {
    private val keys = catalog.associateBy { it.key }
    private val names: Map<String, String> =
        buildMap {
            catalog.forEach { movement ->
                (listOf(movement.key) + dev.trainingplus.core.model.AppLanguage.entries.map { movement.name(it) }).forEach { name ->
                    norm(name).let { putIfAbsent(it, movement.key) }
                    norm(name).replace(" ", "").let { putIfAbsent(it, movement.key) }
                }
            }
        }

    fun movement(key: String): CatalogMovement? = keys[key]

    fun resolve(
        key: String?,
        name: String?,
    ): String? {
        key?.trim()?.let { if (it in keys) return it }
        return listOfNotNull(key, name).firstNotNullOfOrNull { lookup(it) }
    }

    private fun lookup(value: String): String? {
        val n = norm(value)
        val candidates = listOf(n, n.replace(" ", ""), n.removeSuffix("es"), n.removeSuffix("s"), n.replace(" ", "").removeSuffix("s"))
        return candidates.firstNotNullOfOrNull { names[it] }
    }

    private fun norm(value: String) = LibraryRules.searchable(value).replace(Regex("[^a-z0-9]+"), " ").trim()
}

/** User-created movements travel with backups and shares so workouts and results that use them stay resolvable. */
object ExchangeMovements {
    private const val USER_MOVEMENT_PREFIX = "user-"
    private val userKey = Regex("user-[A-Za-z0-9_-]{1,75}")
    private val category = Regex("[A-Z_]{2,40}")

    fun isUser(key: String?): Boolean = key != null && key.startsWith(USER_MOVEMENT_PREFIX)

    /** Exportable copy of a user movement, or null for catalogue movements and unusable entries (untrusted input). */
    fun sanitize(movement: CatalogMovement): CatalogMovement? {
        if (!movement.key.matches(userKey)) return null
        val nameEn = ExchangeText.clean(movement.nameEn, 80) ?: return null
        return movement.copy(
            nameEn = nameEn,
            nameEs = ExchangeText.clean(movement.nameEs, 80) ?: nameEn,
            nameCa = ExchangeText.clean(movement.nameCa, 80),
            nameIt = ExchangeText.clean(movement.nameIt, 80),
            category = movement.category.takeIf { it.matches(category) } ?: return null,
            detail = null,
        )
    }

    /** User movement keys used by the workouts and results in [contents]. */
    fun referenced(contents: ExchangeContents): Set<String> =
        buildSet {
            contents.workouts.forEach { workout ->
                (workout.movements + workout.blocks.flatMap { it.items }).forEach { item -> item.movement?.takeIf(::isUser)?.let(::add) }
            }
            contents.results.forEach { result ->
                result.workout.blocks.forEach { block -> block.items.forEach { item -> item.movement.takeIf(::isUser)?.let(::add) } }
            }
        }
}

/** Converts between the exchange format and the app's domain model. */
class ExchangeConverter(catalog: Collection<CatalogMovement>) {
    private val catalog = catalog.toList()
    val resolver = MovementResolver(catalog)
    private val catalogKeys = catalog.map { it.key }.toSet()

    /** A converter that also resolves [extra] movements (for example user movements carried by an import file). */
    fun withMovements(extra: Collection<CatalogMovement>): ExchangeConverter =
        if (extra.all { it.key in catalogKeys }) this else ExchangeConverter((catalog + extra).distinctBy { it.key })

    data class Converted(val workout: LibraryWorkout, val warnings: List<String>)

    fun workout(
        source: ExchangeWorkout,
        id: String,
        defaultCategory: String,
        extraTags: List<String> = emptyList(),
    ): Converted {
        val name = ExchangeText.clean(source.name, ExchangeLimits.WORKOUT_NAME) ?: throw ExchangeException("A workout has no name.")
        val blocks =
            source.blocks.ifEmpty {
                listOf(
                    ExchangeBlock(
                        format = source.type ?: throw ExchangeException("\"$name\" has no blocks or type."),
                        scoreType = source.scoreType,
                        items = source.movements,
                        rounds = source.rounds,
                        timeCapSec = source.timeCapSec,
                        durationSec = source.durationSec,
                    ),
                )
            }
        if (blocks.size > ExchangeLimits.MAX_BLOCKS) throw ExchangeException("\"$name\" has more than ${ExchangeLimits.MAX_BLOCKS} blocks.")
        if (blocks.any { it.items.size > ExchangeLimits.MAX_ITEMS }) {
            throw ExchangeException("\"$name\" has more than ${ExchangeLimits.MAX_ITEMS} movements in a block.")
        }
        val tags =
            (source.tags.mapNotNull { ExchangeText.clean(it, 40) }.take(ExchangeLimits.MAX_TAGS) + extraTags).distinct()
        val description = ExchangeText.clean(source.description, ExchangeLimits.DESCRIPTION)
        val category =
            ExchangeText.clean(source.category, 40)?.uppercase()?.takeIf { it.matches(Regex("[A-Z_]{2,40}")) } ?: defaultCategory
        val unresolved = mutableListOf<String>()
        val structured =
            blocks.map { block ->
                WorkoutBlock(
                    format = block.format,
                    scoreType = block.scoreType ?: defaultScore(block.format),
                    items =
                        block.items.map { item ->
                            val key = resolver.resolve(item.movement, item.name)
                            if (key == null) unresolved += (item.name ?: item.movement ?: "?")
                            Prescription(
                                movement = key ?: "",
                                reps = item.reps,
                                distanceM = item.distanceM,
                                calories = item.calories,
                                durationSec = item.durationSec,
                                rxLoadKg = item.rxLoadKg ?: item.loadKg?.let { RxLoad(it, it) },
                                rxBoxCm = item.rxBoxCm,
                                relativeLoad = item.relativeLoad,
                                note = ExchangeText.clean(item.note, ExchangeLimits.TEXT),
                            )
                        },
                    rounds = block.rounds,
                    repScheme = block.repScheme,
                    timeCapSec = block.timeCapSec,
                    durationSec = block.durationSec,
                    intervalSec = block.intervalSec,
                    restBetweenRoundsSec = block.restBetweenRoundsSec,
                    splitsOptional = block.splitsOptional,
                    autoFillFromGps = block.autoFillFromGps,
                    label = ExchangeText.clean(block.label, 80),
                    note = ExchangeText.clean(block.note, ExchangeLimits.TEXT),
                    freeform = block.freeform,
                    recordActualSets = block.recordActualSets,
                )
            }
        val candidate =
            LibraryWorkout(
                id = id,
                name = name,
                category = category,
                benchmarkKey = ExchangeText.clean(source.benchmarkKey, 80),
                blocks = structured,
                tags = tags,
                description = description,
                optionalVestKg = source.optionalVestKg,
                gpsTracking = source.gpsTracking,
                clubProvenance = source.clubProvenance,
            )
        val problem =
            if (unresolved.isNotEmpty()) {
                "Unknown movements: ${unresolved.distinct().joinToString(", ")}."
            } else {
                runCatching { TrackingRules.validateCustom(candidate.copy(id = "custom-check"), catalogKeys) }
                    .exceptionOrNull()?.let { it.message ?: "Its structure isn't supported." }
            }
        if (problem == null) return Converted(candidate, emptyList())
        return Converted(quickLog(candidate, blocks), listOf("\"$name\" was imported as a quick-log workout (text only). $problem"))
    }

    /** Text-only fallback: the workout text goes into the description and only the overall result is logged. */
    private fun quickLog(
        candidate: LibraryWorkout,
        blocks: List<ExchangeBlock>,
    ): LibraryWorkout {
        val first = blocks.first()
        val type =
            when (first.format) {
                WorkoutFormat.AMRAP -> if (first.durationSec ?: first.timeCapSec != null) FreeformType.AMRAP else FreeformType.FOR_TIME
                WorkoutFormat.STRENGTH -> FreeformType.MAX_LOAD
                else -> FreeformType.FOR_TIME
            }
        val duration =
            when (type) {
                FreeformType.AMRAP -> first.durationSec ?: first.timeCapSec
                FreeformType.FOR_TIME -> first.timeCapSec
                FreeformType.MAX_LOAD -> first.durationSec
            }?.takeIf { it in 1..359999 }
        val text = listOfNotNull(candidate.description, blocks.joinToString("\n\n") { describe(it) }).joinToString("\n\n")
        val workout =
            FreeformWorkouts.build("custom-check", candidate.name, text, type, duration)
        return workout.copy(
            id = candidate.id,
            category = candidate.category,
            tags = (candidate.tags + FreeformWorkouts.TAG).distinct(),
        )
    }

    fun describe(block: ExchangeBlock): String {
        val head =
            listOfNotNull(
                block.label,
                block.format.name.replace('_', ' '),
                block.rounds?.let { "$it rounds" },
                block.durationSec?.let { clock(it) },
                block.timeCapSec?.let { "cap " + clock(it) },
            ).joinToString(" · ")
        val lines =
            block.items.map { item ->
                val name = item.movement?.let { resolver.movement(it)?.nameEn } ?: item.name ?: item.movement ?: "?"
                listOfNotNull(
                    item.reps?.toString(),
                    item.distanceM?.let { "${it.toInt()} m" },
                    item.calories?.let { "$it cal" },
                    item.durationSec?.let { "${it}s" },
                    name,
                    (item.rxLoadKg?.male ?: item.loadKg)?.let { "@ ${it}kg" },
                    item.note,
                ).joinToString(" ")
            }
        return (listOf(head) + lines.map { "• $it" } + listOfNotNull(block.note)).joinToString("\n")
    }

    private fun clock(seconds: Int): String =
        if (seconds >= 3600) {
            "%d:%02d:%02d".format(seconds / 3600, seconds / 60 % 60, seconds % 60)
        } else {
            "%d:%02d".format(seconds / 60, seconds % 60)
        }

    fun export(workout: LibraryWorkout): ExchangeWorkout {
        require(!workout.isHealthConnect) { "Health Connect workouts remain local and cannot be exported." }
        return ExchangeWorkout(
            id = workout.id,
            name = workout.name,
            category = workout.category,
            description = workout.description,
            tags = workout.tags,
            blocks =
                workout.blocks.map { block ->
                    ExchangeBlock(
                        format = block.format,
                        scoreType = block.scoreType,
                        items =
                            block.items.map {
                                ExchangeMovement(
                                    movement = it.movement,
                                    reps = it.reps,
                                    distanceM = it.distanceM,
                                    calories = it.calories,
                                    durationSec = it.durationSec,
                                    rxLoadKg = it.rxLoadKg,
                                    rxBoxCm = it.rxBoxCm,
                                    relativeLoad = it.relativeLoad,
                                    note = it.note,
                                )
                            },
                        rounds = block.rounds,
                        repScheme = block.repScheme,
                        timeCapSec = block.timeCapSec,
                        durationSec = block.durationSec,
                        intervalSec = block.intervalSec,
                        restBetweenRoundsSec = block.restBetweenRoundsSec,
                        splitsOptional = block.splitsOptional,
                        autoFillFromGps = block.autoFillFromGps,
                        label = block.label,
                        note = block.note,
                        freeform = block.freeform,
                        recordActualSets = block.recordActualSets,
                    )
                },
            benchmarkKey = workout.benchmarkKey,
            optionalVestKg = workout.optionalVestKg,
            gpsTracking = workout.gpsTracking,
            clubProvenance = workout.clubProvenance,
        )
    }

    fun export(program: Program): ExchangeProgram =
        ExchangeProgram(
            id = program.id,
            name = program.name,
            description = program.description,
            discipline = program.discipline,
            level = program.level,
            weeks = program.weeks,
            sessionsPerWeek = program.sessionsPerWeek,
            sessions =
                ProgramSchedule.ordered(program).map {
                    ExchangeSession(
                        id = it.id,
                        week = it.week,
                        index = it.index,
                        workoutId = it.workoutId,
                        title = it.title,
                        notes = it.notes,
                        suggestedDayOfWeek = it.suggestedDay?.let { day -> DayOfWeek.of(day).name },
                        targets = it.targets.takeIf { targets -> targets.isNotEmpty() },
                    )
                },
            reviewed = program.reviewed.takeIf { !it },
            scheduleMode = program.scheduleMode.takeIf { it != ProgramScheduleMode.CALENDAR },
            restDaysBetweenSessions = program.restDaysBetweenSessions.takeIf { it != 0 },
            targets = program.targets.takeIf { it.isNotEmpty() },
            draft = program.draft.takeIf { it },
        )

    /** Builds a validated program; [workoutRef] maps a file/library workout id to its final id or null when dangling. */
    fun program(
        source: ExchangeProgram,
        id: String,
        programSource: ProgramSource,
        reviewed: Boolean,
        now: Long,
        sessionId: (ExchangeSession) -> String,
        workoutRef: (String) -> String?,
    ): Program {
        val name = ExchangeText.clean(source.name, 80) ?: throw ExchangeException("A program has no name.")
        val sessions =
            source.sessions.map { session ->
                val workoutId =
                    session.workoutId?.let { ref ->
                        workoutRef(ref)
                            ?: throw ExchangeException(
                                "\"$name\" week ${session.week} session ${session.index} uses a missing workout ($ref).",
                            )
                    }
                ProgramSession(
                    id = sessionId(session),
                    week = session.week,
                    index = session.index,
                    workoutId = workoutId,
                    title = ExchangeText.clean(session.title, 80),
                    notes = ExchangeText.clean(session.notes, ExchangeLimits.TEXT),
                    suggestedDay =
                        session.suggestedDayOfWeek?.let { day ->
                            runCatching { DayOfWeek.valueOf(day.trim().uppercase()).value }.getOrElse {
                                throw ExchangeException("\"$name\": unknown day \"${ExchangeText.clean(day, 20)}\".")
                            }
                        },
                    targets =
                        session.targets.orEmpty().map { target ->
                            target.copy(label = ExchangeText.clean(target.label, 80))
                        },
                )
            }
        val program =
            Program(
                id = id,
                name = name,
                description = ExchangeText.clean(source.description, 2000).orEmpty(),
                discipline = source.discipline,
                level = source.level,
                weeks = source.weeks,
                sessionsPerWeek = source.sessionsPerWeek,
                source = programSource,
                sessions = sessions,
                reviewed = reviewed,
                draft = source.draft ?: false,
                createdAt = now,
                updatedAt = now,
                scheduleMode = source.scheduleMode ?: ProgramScheduleMode.CALENDAR,
                restDaysBetweenSessions = source.restDaysBetweenSessions ?: 0,
                targets =
                    source.targets.orEmpty().map { target ->
                        target.copy(label = ExchangeText.clean(target.label, 80))
                    },
            )
        try {
            ProgramSchedule.validate(program)
        } catch (error: IllegalArgumentException) {
            throw ExchangeException("\"$name\": ${error.message}")
        }
        return program
    }

    companion object {
        fun defaultScore(format: WorkoutFormat): ScoreType =
            when (format) {
                WorkoutFormat.FOR_TIME -> ScoreType.TIME
                WorkoutFormat.AMRAP -> ScoreType.ROUNDS_REPS
                WorkoutFormat.EMOM -> ScoreType.COMPLETION
                WorkoutFormat.INTERVALS, WorkoutFormat.TABATA -> ScoreType.EACH_ROUND_REPS
                WorkoutFormat.STRENGTH -> ScoreType.LOAD
                WorkoutFormat.MAX_REPS -> ScoreType.REPS
                WorkoutFormat.DEATH_BY -> ScoreType.ROUNDS_REPS
                WorkoutFormat.ENDURANCE -> ScoreType.TIME
            }
    }
}

fun ExchangeEnvelope.encode(): String {
    val hasSetNotes =
        contents.results.any { result ->
            result.blocks.any { block -> block.performedSets.any { it.notes.isNotBlank() } }
        }
    val hasActualSets =
        contents.workouts.any { it.blocks.any { block -> block.recordActualSets } } ||
            contents.results.any {
                it.workout.blocks.any {
                        block ->
                    block.recordActualSets
                } || it.blocks.any { block -> block.performedSets.isNotEmpty() }
            }
    val hasStructuredPrograms =
        contents.programs.any {
            it.scheduleMode != null || it.restDaysBetweenSessions != null || !it.targets.isNullOrEmpty() ||
                it.draft == true ||
                it.sessions.any { session -> !session.targets.isNullOrEmpty() }
        } ||
            contents.enrollments.any {
                it.pausedAt != null ||
                    it.scheduleShiftDays != 0 ||
                    it.adjustments.isNotEmpty()
            } ||
            contents.sessionCompletions.any {
                it.status != SessionCompletionStatus.COMPLETED ||
                    it.performedWorkoutId != null ||
                    it.notes != null
            }
    // Older readers would drop these definitions and could not open workouts/results that use them.
    val hasUserMovements = contents.movements.isNotEmpty() || ExchangeMovements.referenced(contents).isNotEmpty()
    val featureVersion =
        when {
            hasUserMovements -> 5
            hasSetNotes -> 4
            hasStructuredPrograms -> 3
            hasActualSets -> 2
            else -> EXCHANGE_SCHEMA_VERSION
        }
    val requiredVersion = maxOf(schemaVersion, featureVersion)
    val output = if (requiredVersion != schemaVersion) copy(schemaVersion = requiredVersion) else this
    return ExchangeJson.encodeToString(ExchangeEnvelope.serializer(), output)
}
