package dev.trainingplus.core.domain

import dev.trainingplus.core.model.AppLanguage
import dev.trainingplus.core.model.CatalogMovement
import dev.trainingplus.core.model.LibraryWorkout
import dev.trainingplus.core.model.Measure
import dev.trainingplus.core.model.Prescription
import dev.trainingplus.core.model.RxLoad
import dev.trainingplus.core.model.ScanBlock
import dev.trainingplus.core.model.ScanMovement
import dev.trainingplus.core.model.ScoreType
import dev.trainingplus.core.model.WorkoutBlock
import dev.trainingplus.core.model.WorkoutFormat
import dev.trainingplus.core.model.WorkoutScanDraft
import java.text.Normalizer
import java.util.Locale

/** Deterministic text interpretation. Missing information stays missing until reviewed. */
class WorkoutTextParser(catalogue: Collection<CatalogMovement>) {
    private val movements = catalogue.associateBy { it.key }
    private val aliases =
        buildMap<String, MutableSet<String>> {
            catalogue.forEach { movement ->
                val names = AppLanguage.entries.flatMap { listOf(movement.name(it), movement.name(it) + "s") } + movement.key
                (names + shortNames[movement.key].orEmpty()).forEach {
                    getOrPut(normalize(it)) { mutableSetOf() }.add(movement.key)
                }
            }
        }

    fun parse(text: String): WorkoutScanDraft {
        require(text.length <= 30_000) { "Workout text exceeds 30,000 characters." }
        require(text.lineSequence().count() <= 300) { "Use no more than 300 lines per scan." }
        var name = ""
        val blocks = mutableListOf<ScanBlock>()
        var block = ScanBlock()
        for (raw in text.lines().map(String::trim).filter(String::isNotEmpty)) {
            val line = normalize(raw)
            val format = detectFormat(line)
            val timing = timeInSeconds(raw)
            if (format != null) {
                if (block.items.isNotEmpty()) {
                    blocks.add(block)
                    block = ScanBlock()
                }
                block = block.copy(format = format.name)
                if (format == WorkoutFormat.AMRAP || format == WorkoutFormat.EMOM) {
                    block = block.copy(durationSec = timing?.toString().orEmpty())
                }
                if (format == WorkoutFormat.EMOM) block = block.copy(intervalSec = "60")
                if (format == WorkoutFormat.INTERVALS && Regex("\\b(every|cada|ogni)\\b").containsMatchIn(line)) {
                    block = block.copy(intervalSec = timing?.toString().orEmpty())
                }
                val rounds = Regex("(\\d+)\\s*(?:rounds?|rondas?|rondes?|giri|sets?|series?|serie)\\b").find(line)?.groupValues?.get(1)
                block = block.copy(rounds = rounds ?: block.rounds)
                // Do not discard prescriptions printed on the same line as a format heading.
                val rest = raw.substringAfter(':', "").trim()
                if (rest.isNotEmpty() && rest.any(Char::isLetter) && resolve(rest).movement.isNotBlank()) {
                    block = block.copy(items = block.items + resolve(rest))
                } else if (rest.isNotEmpty() && rest.any(Char::isLetter) && timing == null) {
                    block = block.copy(unresolved = block.unresolved + raw)
                }
                continue
            }
            if (Regex("\\b(time cap|cap|limite|limit|limite de tiempo|temps limit|tempo limite)\\b").containsMatchIn(line)) {
                block =
                    block.copy(
                        capSec = timing?.toString().orEmpty(),
                        unresolved = block.unresolved + if (timing == null) listOf(raw) else emptyList(),
                    )
                continue
            }
            if (Regex("^(rest|descanso|descans|riposo|recupero)\\b").containsMatchIn(line)) {
                block =
                    block.copy(
                        restSec = timing?.toString().orEmpty(),
                        unresolved = block.unresolved + if (timing == null) listOf(raw) else emptyList(),
                    )
                continue
            }
            if (Regex("^\\d+(?:\\s*[-–]\\s*\\d+)+$").matches(raw)) {
                block = block.copy(scheme = raw.replace('–', '-'))
                continue
            }
            val roundsMatch = Regex("^(\\d+)\\s*(?:rounds?|rondas?|rondes?|giri|sets?|series?|serie)$").matchEntire(line)
            if (roundsMatch != null) {
                block = block.copy(rounds = roundsMatch.groupValues[1])
                continue
            }
            val item = resolve(raw)
            if (name.isBlank() && blocks.isEmpty() && block.items.isEmpty() &&
                block.format.isBlank() && item.movement.isBlank() && item.quantity.isBlank() &&
                !Regex("\\b(rx|scaled|escalado|part|parte|wod)\\b").containsMatchIn(line)
            ) {
                name = raw
            } else if (Regex("^(rx|scaled|escalado|part|parte|wod)\\b").containsMatchIn(line)) {
                block = block.copy(unresolved = block.unresolved + raw)
            } else {
                block = block.copy(items = block.items + item)
            }
        }
        if (block.items.isNotEmpty() || block.format.isNotEmpty() || block.unresolved.isNotEmpty() || blocks.isEmpty()) blocks.add(block)
        return WorkoutScanDraft(name = name, sourceText = text, blocks = blocks)
    }

    fun resolve(raw: String): ScanMovement {
        val loadMatch =
            Regex(
                "(\\d+(?:[.,]\\d+)?)(?:\\s*/\\s*(\\d+(?:[.,]\\d+)?))?\\s*(kg|kgs|lb|lbs)\\b",
                RegexOption.IGNORE_CASE,
            ).find(raw)
        val withoutLoad = (if (loadMatch == null) raw else raw.removeRange(loadMatch.range)).trim().removePrefix("•").trim()
        val units =
            "km|meters?|metres?|metros?|metri|m|calories|calorias|calorie|cals?|" +
                "reps?|repeticions?|ripetizioni|seconds?|segundos?|segons?|secondi|sec|s"
        val amount =
            Regex("^\\s*(\\d+(?:[.,]\\d+)?)\\s*(?:($units)\\b)?", RegexOption.IGNORE_CASE).find(withoutLoad)
                ?: Regex("(\\d+(?:[.,]\\d+)?)\\s*($units)\\s*$", RegexOption.IGNORE_CASE).find(withoutLoad)
        val unit = normalize(amount?.groupValues?.get(2).orEmpty())
        var quantity = amount?.groupValues?.get(1).orEmpty().replace(',', '.')
        if (unit == "km") quantity = quantity.toDoubleOrNull()?.times(1000)?.toString().orEmpty()
        val label =
            (if (amount == null) withoutLoad else withoutLoad.removeRange(amount.range))
                .replace(Regex("[@()]"), " ").trim()
        val canonical = normalize(label)
        val expectedMeasure =
            when {
                unit in setOf("m", "km", "meter", "meters", "metre", "metres", "metro", "metros", "metri") -> Measure.DISTANCE
                unit.startsWith("cal") -> Measure.CALORIES
                unit in setOf("s", "sec", "second", "seconds", "segundo", "segundos", "segon", "segons", "secondi") -> Measure.TIME
                unit.startsWith("rep") || unit == "ripetizioni" -> Measure.REPS
                else -> null
            }
        val allExact = aliases[canonical].orEmpty()
        val exact = allExact.filter { expectedMeasure == null || movements[it]?.measure == expectedMeasure }.ifEmpty { allExact.toList() }
        val suggestions =
            if (exact.isNotEmpty()) {
                exact.toList()
            } else {
                aliases.entries.filter { (alias, _) ->
                    canonical.length >= 4 && alias.length >= 4 && editDistance(canonical, alias) <= 2
                }.flatMap { it.value }.distinct().take(5)
            }
        val selected = exact.singleOrNull().orEmpty()
        val movement = movements[selected]
        val wrongMeasure =
            when {
                unit in setOf("m", "km", "meter", "meters", "metre", "metres", "metro", "metros", "metri") ->
                    movement?.measure != Measure.DISTANCE
                unit.startsWith("cal") -> movement?.measure != Measure.CALORIES
                unit in setOf("s", "sec", "second", "seconds", "segundo", "segundos", "segon", "segons", "secondi") ->
                    movement?.measure != Measure.TIME
                else -> false
            }
        val remainderNumbers = Regex("\\d").containsMatchIn(label)
        val unitMeasures = setOf(Measure.DISTANCE, Measure.TIME, Measure.CALORIES)
        val missingUnit = quantity.isNotBlank() && unit.isBlank() && movement?.measure in unitMeasures
        return ScanMovement(
            source = raw,
            movement = selected,
            candidates = suggestions,
            quantity = quantity,
            load = loadMatch?.groupValues?.get(1).orEmpty().replace(',', '.'),
            femaleLoad = loadMatch?.groupValues?.get(2).orEmpty().replace(',', '.'),
            loadUnit = loadMatch?.groupValues?.get(3)?.lowercase(Locale.ROOT)?.let { if (it.startsWith("kg")) "kg" else "lb" }.orEmpty(),
            note = if (selected.isBlank() || wrongMeasure || remainderNumbers || missingUnit) raw else "",
            needsReview = selected.isBlank() || wrongMeasure || remainderNumbers || missingUnit,
        )
    }

    fun scoreFor(block: ScanBlock): ScoreType {
        val format = WorkoutFormat.valueOf(block.format)
        return when (format) {
            WorkoutFormat.FOR_TIME -> if (block.capSec.isBlank()) ScoreType.TIME else ScoreType.TIME_OR_REPS
            WorkoutFormat.AMRAP ->
                if (block.items.any { movements[it.movement]?.measure != Measure.REPS }) ScoreType.ROUNDS else ScoreType.ROUNDS_REPS
            WorkoutFormat.DEATH_BY -> ScoreType.ROUNDS_REPS
            WorkoutFormat.STRENGTH -> ScoreType.LOAD_SETS
            else -> LibraryRules.allowedScores(format).first()
        }
    }

    fun workout(
        draft: WorkoutScanDraft,
        id: String,
    ): LibraryWorkout {
        require(draft.name.trim().length in 1..100) { "Enter a workout name (1-100 characters)." }

        fun positive(
            value: String,
            label: String,
            required: Boolean = false,
        ): Int? {
            require(!required || value.isNotBlank()) { "Complete $label." }
            return if (value.isBlank()) {
                null
            } else {
                requireNotNull(value.toIntOrNull()) { "Use whole numbers for $label." }
                    .also { require(it > 0) { "$label must be positive." } }
            }
        }
        val blocks =
            draft.blocks.mapIndexed { index, block ->
                require(block.unresolved.isEmpty()) { "Review unmatched text in block ${index + 1}." }
                val format = WorkoutFormat.entries.find { it.name == block.format }
                requireNotNull(format) { "Choose the format for block ${index + 1}." }
                val scheme = WorkoutSchemes.parse(block.scheme)
                require(
                    scheme == null || format in setOf(WorkoutFormat.FOR_TIME, WorkoutFormat.AMRAP),
                ) { "Rep schemes need for-time or AMRAP format." }
                val duration = positive(block.durationSec, "duration", format == WorkoutFormat.AMRAP)
                val cap = positive(block.capSec, "time cap")
                require(cap == null || format == WorkoutFormat.FOR_TIME) { "Time cap is supported on for-time blocks." }
                val rounds =
                    positive(block.rounds, "rounds", format in setOf(WorkoutFormat.EMOM, WorkoutFormat.INTERVALS, WorkoutFormat.TABATA))
                val interval =
                    positive(
                        block.intervalSec,
                        "interval",
                        format in setOf(WorkoutFormat.EMOM, WorkoutFormat.INTERVALS, WorkoutFormat.TABATA),
                    )
                val inferredScore = scoreFor(block)
                val score = if (block.score.isBlank()) inferredScore else ScoreType.valueOf(block.score)
                val items =
                    block.items.map { row ->
                        require(!row.needsReview) { "Confirm the interpretation of: ${row.source}" }
                        val movement = requireNotNull(movements[row.movement]) { "Select a local movement for: ${row.source}" }

                        fun decimal(
                            value: String,
                            label: String,
                        ): Double =
                            requireNotNull(value.replace(',', '.').toDoubleOrNull()) { "Complete $label." }
                                .also { require(it.isFinite() && it > 0) { "$label must be positive." } }
                        val load =
                            if (row.load.isBlank()) {
                                require(row.femaleLoad.isBlank()) { "Complete both loads." }
                                null
                            } else {
                                require(row.loadUnit in setOf("kg", "lb")) { "Choose kg or lb for the load." }
                                val factor = if (row.loadUnit == "lb") ScoreRules.POUNDS_TO_KG else 1.0
                                val male = decimal(row.load, "load") * factor
                                RxLoad(male, if (row.femaleLoad.isBlank()) male else decimal(row.femaleLoad, "female load") * factor)
                            }
                        Prescription(
                            movement = movement.key,
                            reps =
                                if (movement.measure == Measure.REPS && scheme == null) {
                                    positive(
                                        row.quantity,
                                        "repetitions",
                                        true,
                                    )
                                } else {
                                    null
                                },
                            distanceM = if (movement.measure == Measure.DISTANCE) decimal(row.quantity, "distance in metres") else null,
                            calories = if (movement.measure == Measure.CALORIES) positive(row.quantity, "machine calories", true) else null,
                            durationSec = if (movement.measure == Measure.TIME) positive(row.quantity, "seconds", true) else null,
                            rxLoadKg = load,
                            note = row.note.ifBlank { null },
                        )
                    }
                WorkoutBlock(
                    format = format,
                    scoreType = score,
                    items = items,
                    rounds = rounds,
                    repScheme = scheme,
                    durationSec = duration,
                    timeCapSec = cap,
                    intervalSec = interval,
                    restBetweenRoundsSec = positive(block.restSec, "rest"),
                )
            }
        return LibraryWorkout(
            id = id,
            name = draft.name.trim(),
            category = "CUSTOM",
            blocks = blocks,
            tags = listOf("custom", "photo-import"),
            description = draft.sourceText.ifBlank { null },
        ).also { TrackingRules.validateCustom(it, movements.keys) }
    }

    companion object {
        private val shortNames =
            mapOf(
                "double_under" to listOf("du", "double unders", "dobles"),
                "hspu" to listOf("hspu", "handstand push ups"),
                "c2b_pull_up" to listOf("c2b", "chest to bar"),
                "clean_and_jerk" to listOf("c&j", "clean and jerk"),
                "toes_to_bar" to listOf("t2b", "toes to bar"),
                "wall_ball" to listOf("wall balls", "wallballs"),
                "pull_up" to listOf("pull ups", "pullups", "dominadas"),
                "push_up" to listOf("push ups", "pushups", "flexiones"),
                "sit_up" to listOf("sit ups", "situps"),
                "air_squat" to listOf("air squats", "sentadillas"),
                "burpee" to listOf("burpees"),
                "thruster" to listOf("thrusters"),
                "deadlift" to listOf("deadlifts", "peso muerto"),
                "run" to listOf("running", "carrera", "correr"),
                "row" to listOf("row", "remo"),
                "row_cal" to listOf("row", "remo", "row calories"),
                "ski" to listOf("ski", "skierg"),
                "ski_cal" to listOf("ski", "skierg"),
                "bike_cal" to listOf("bike", "assault bike", "bicicleta"),
            )

        fun normalize(value: String): String =
            Normalizer.normalize(value.lowercase(Locale.ROOT), Normalizer.Form.NFD)
                .replace(Regex("\\p{M}+"), "").replace(Regex("[_\\-()]"), " ")
                .replace(Regex("\\s+"), " ").trim()

        private fun detectFormat(line: String): WorkoutFormat? =
            when {
                Regex("\\bamrap\\b").containsMatchIn(line) -> WorkoutFormat.AMRAP
                Regex("\\bemom\\b").containsMatchIn(line) -> WorkoutFormat.EMOM
                Regex("\\b(for time|por tiempo|per temps|a tempo|chipper)\\b").containsMatchIn(line) -> WorkoutFormat.FOR_TIME
                Regex("\\btabata\\b").containsMatchIn(line) -> WorkoutFormat.TABATA
                Regex("\\b(intervals?|intervalos?|intervalli)\\b").containsMatchIn(line) -> WorkoutFormat.INTERVALS
                Regex("^(every|cada|ogni)\\s+\\d+").containsMatchIn(line) -> WorkoutFormat.INTERVALS
                Regex("\\b(strength|fuerza|forca|forza)\\b").containsMatchIn(line) -> WorkoutFormat.STRENGTH
                Regex("\\bdeath by\\b").containsMatchIn(line) -> WorkoutFormat.DEATH_BY
                else -> null
            }

        fun timeInSeconds(text: String): Int? {
            Regex("(?<!\\d)(\\d{1,3}):(\\d{2})(?!\\d)").find(text)?.let {
                val seconds = it.groupValues[2].toInt()
                return if (seconds < 60) it.groupValues[1].toInt() * 60 + seconds else null
            }
            val normalized = normalize(text)
            val minutes = Regex("(\\d+)\\s*(?:min(?:ute|uto)?s?)\\b").find(normalized)?.groupValues?.get(1)?.toIntOrNull()
            val seconds = Regex("(\\d+)\\s*(?:s|sec(?:ond)?s?|seg(?:undo)?s?)\\b").find(normalized)?.groupValues?.get(1)?.toIntOrNull()
            return if (minutes == null && seconds == null) null else ((minutes ?: 0) * 60 + (seconds ?: 0)).takeIf { it > 0 }
        }

        private fun editDistance(
            a: String,
            b: String,
        ): Int {
            if (kotlin.math.abs(a.length - b.length) > 2) return 3
            var previous = IntArray(b.length + 1) { it }
            for (i in a.indices) {
                val current = IntArray(b.length + 1)
                current[0] = i + 1
                for (j in b.indices) {
                    current[j + 1] = minOf(current[j] + 1, previous[j + 1] + 1, previous[j] + if (a[i] == b[j]) 0 else 1)
                }
                previous = current
            }
            return previous[b.length]
        }
    }
}
