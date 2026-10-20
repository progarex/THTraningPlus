package dev.trainingplus.domain

import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.Instant
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneOffset
import java.util.UUID

fun JSONObject.rows(key: String): List<JSONObject> {
    val array = opt(key)
    require(array is JSONArray) { "$key must be an array." }
    return (0 until array.length()).map {
        array.opt(it).also { row -> require(row is JSONObject) { "$key must contain objects." } } as JSONObject
    }
}

fun JSONObject.copy(): JSONObject = JSONObject(toString())

fun JSONObject.nullableLong(key: String): Long? {
    val value = opt(key)
    if (value == null || value === JSONObject.NULL) return null
    require(value is Int || value is Long) { "$key must be an integer." }
    return (value as Number).toLong()
}

object Journal {
    const val SAMPLE_WORKOUT_ID = "33333333-3333-4333-8333-333333333333"
    const val SAMPLE_SECTION_ID = "44444444-4444-4444-8444-444444444444"
    val formats: List<String> = listOf("strength", "forTime", "amrap", "emom", "intervals", "tabata", "chipper", "maxEffort", "cardio", "notes", "free")
    val scoring: List<String> = listOf("none", "time", "roundsReps", "load", "reps", "distance", "calories", "passFail")
    private const val MAX_BACKUP_BYTES = 20 * 1024 * 1024
    private const val MAX_QUANTITY = 100_000_000_000L
    private val uuid = Regex("^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[1-8][0-9a-fA-F]{3}-[89abAB][0-9a-fA-F]{3}-[0-9a-fA-F]{12}$")
    private val legacyFields = mapOf("loadKg" to "loadGrams", "durationSeconds" to "durationMs", "distanceMeters" to "distanceMm", "seconds" to "durationMs", "restSeconds" to "restMs", "timerStartedElapsed" to "timerStartedElapsedMs")
    private val metrics = listOf("reps", "loadGrams", "durationMs", "distanceMm", "rounds", "calories")
    private val movementNames = listOf("Air squat", "Push-up", "Walking lunge", "Plank", "Kettlebell swing", "Run")

    private fun movementId(index: Int) = "11111111-1111-4111-8111-${(index + 1).toString().padStart(12, '0')}"
    private fun exerciseId(index: Int) = "22222222-2222-4222-8222-${(index + 1).toString().padStart(12, '0')}"
    private fun obj(vararg entries: Pair<String, Any?>) = JSONObject().apply {
        entries.forEach { (key, value) -> put(key, value ?: JSONObject.NULL) }
    }
    private fun array(values: Iterable<Any>) = JSONArray().apply { values.forEach { put(it) } }
    private fun present(value: Any?) = value != null && value !== JSONObject.NULL

    fun initialData(): JSONObject = obj(
        "schemaVersion" to 2,
        "movements" to array(movementNames.mapIndexed { i, name ->
            obj("id" to movementId(i), "name" to name, "custom" to false, "archived" to false)
        }),
        "workouts" to array(listOf(obj(
            "id" to SAMPLE_WORKOUT_ID, "version" to 1, "name" to "Everyday foundation",
            "notes" to "Original sample • Move at a comfortable pace.", "source" to true, "archived" to false,
            "sections" to array(listOf(obj(
                "id" to SAMPLE_SECTION_ID, "name" to "Steady practice", "format" to "forTime",
                "rounds" to 3, "durationMs" to 600000, "restMs" to 30000,
                "exercises" to array((0..1).map { i ->
                    obj("id" to exerciseId(i), "movementId" to movementId(i), "name" to movementNames[i],
                        "reps" to if (i == 0) 10 else 6, "loadGrams" to 0)
                })
            )))
        ))),
        "sessions" to JSONArray(), "drafts" to JSONArray(),
        "preferences" to obj("unit" to "kg", "theme" to "dark", "locale" to "en", "variant" to "rx")
    )

    /** Validate the whole candidate before replacing any durable state. Never mutates it. */
    fun validate(data: JSONObject) {
        require(data.nullableLong("schemaVersion") == 2L) { "Unsupported local quantity schema." }
        inspect(data)
        val collections = listOf("movements", "workouts", "sessions", "drafts").associateWith { key ->
            data.rows(key).also { rows ->
                require(rows.size <= 100000) { "Too many $key." }
                val ids = HashSet<String>()
                rows.forEach { require(ids.add(id(it, "id"))) { "Duplicate $key ID." } }
            }
        }
        val movements = collections.getValue("movements")
        val movementIds = movements.map { it.getString("id") }.toSet()
        movements.forEach {
            text(it, "name", 200, nonempty = true)
            flag(it, "custom"); flag(it, "archived")
            optionalFlag(it, "bodyweight")
            optionalObject(it, "domain")?.let { domain -> validateMovement(domain, it.getString("id"), it.getString("name")) }
        }
        val workouts = collections.getValue("workouts")
        workouts.forEach {
            validateWorkout(it, movementIds)
            flag(it, "source"); flag(it, "archived")
        }
        collections.getValue("drafts").forEach { draft ->
            require(workouts.none { it.getString("id") == draft.getString("id") && it.opt("source") == true }) { "Read-only samples cannot have drafts." }
            require(draft.opt("source") == false) { "Invalid draft source." }
            validateWorkout(draft, movementIds, draft = true)
            flag(draft, "archived")
            optionalChoice(draft, "inputUnit", setOf("kg", "lb"))
            optionalObject(draft, "rawInputs")?.let { raw ->
                require(raw.length() <= 100000)
                raw.keys().forEach { key ->
                    text(raw, key, 200)
                    require(key.length <= 250) { "Invalid draft input key." }
                }
            }
        }
        var active = 0
        collections.getValue("sessions").forEach { session ->
            choice(session, "status", setOf("running", "paused", "finished", "abandoned"))
            val status = session.getString("status")
            if (status == "running" || status == "paused") active++
            optionalFlag(session, "passed")
            val snapshot = session.opt("snapshot")
            require(snapshot is JSONObject) { "Session snapshot is missing." }
            // A historical snapshot is self-contained; deleted catalogue entries do not invalidate history.
            validateWorkout(snapshot, null)
            date(session, "startedAt", required = true)
            date(session, "anchor")
            date(session, "endedAt")
            require(status != "running" || present(session.opt("anchor"))) { "Running session requires an anchor." }
            quantity(session, "elapsedMilliseconds", required = true)
            if (session.has("timerRecovery")) {
                val recovery = session.opt("timerRecovery")
                require(recovery is JSONObject) { "Timer recovery must be an object." }
                choice(recovery, "reason", setOf("wallClockJump"))
                quantity(recovery, "trustedElapsedMs", required = true)
                require(status == "paused" && !present(session.opt("anchor"))) { "Timer recovery requires a paused checkpoint." }
            }
            choice(session, "variant", setOf("rx", "scaled"))
            val sections = snapshot.rows("sections")
            val exercises = HashMap<String, String>()
            sections.forEach { section ->
                val rows = section.rows("exercises")
                if (rows.isEmpty() && section.getString("format") == "free") {
                    exercises[section.getString("id")] = section.getString("id")
                } else rows.forEach { exercises[it.getString("id")] = section.getString("id") }
            }
            if (present(session.opt("timerSectionId"))) {
                val sectionId = id(session, "timerSectionId")
                val section = sections.find { it.getString("id") == sectionId }
                require(section != null && sectionDuration(section) != null) { "Invalid section timer." }
                quantity(session, "timerStartedElapsedMs", required = true)
            } else {
                quantity(session, "timerStartedElapsedMs")
            }
            val logs = session.rows("logs")
            require(logs.size <= 100000) { "Too many actuals." }
            val ids = HashSet<String>()
            logs.forEach { log ->
                require(ids.add(id(log, "id"))) { "Duplicate actual ID." }
                val exercise = id(log, "exerciseId")
                require(exercises[exercise] == id(log, "sectionId")) { "Actual does not belong to its snapshot." }
                flag(log, "completed")
                metrics.forEach { quantity(log, it) }
                require(log.opt("completed") != true || metrics.any { (log.nullableLong(it) ?: 0) > 0 }) {
                    "Enter a positive actual before completing a record."
                }
            }
        }
        require(active <= 1) { "Only one active session is allowed." }
        val preferences = data.opt("preferences")
        require(preferences is JSONObject) { "Invalid preferences." }
        choice(preferences, "unit", setOf("kg", "lb"))
        choice(preferences, "theme", setOf("system", "dark", "light"))
        choice(preferences, "locale", setOf("en", "es"))
        choice(preferences, "variant", setOf("rx", "scaled"))
        val originals = initialData()
        for (key in listOf("movements", "workouts")) {
            originals.rows(key).forEach { original ->
                val imported = collections.getValue(key).find { it.getString("id") == original.getString("id") }
                require(imported != null && same(original, imported)) { "Original sample content must remain unchanged." }
            }
        }
        val originalMovementIds = originals.rows("movements").map { it.getString("id") }.toSet()
        require(movements.none { it.opt("custom") == false && it.getString("id") !in originalMovementIds }) { "Unknown original movement." }
        require(workouts.none { it.opt("source") == true && it.getString("id") != SAMPLE_WORKOUT_ID }) { "Unknown original workout." }
    }

    fun encodeBackup(data: JSONObject): String {
        validate(data)
        return obj("format" to "training-plus-backup", "version" to 2,
            "exportedAt" to Instant.now().toString(), "data" to data.copy()).toString(2).also {
            require(it.toByteArray(Charsets.UTF_8).size <= MAX_BACKUP_BYTES) { "Backup exceeds the 20 MB limit." }
        }
    }

    fun decodeBackup(text: String): JSONObject {
        require(text.length <= MAX_BACKUP_BYTES && text.toByteArray(Charsets.UTF_8).size <= MAX_BACKUP_BYTES) { "Backup exceeds the 20 MB limit." }
        val envelope = StrictJson(text).read()
        require(envelope is JSONObject && envelope.opt("format") == "training-plus-backup") { "Unsupported backup format." }
        val version = envelope.nullableLong("version")
        require(version == 1L || version == 2L) { "Unsupported backup version." }
        val source = envelope.opt("data")
        require(source is JSONObject) { "Backup data must be an object." }
        val data = if (version == 1L) migrate(source) else source
        validate(data)
        return data.copy()
    }

    fun duplicateWorkout(source: JSONObject): JSONObject {
        inspect(source)
        validateWorkout(source, null)
        val next = source.copy()
        val name = source.getString("name")
        next.put("id", UUID.randomUUID().toString()).put("name", name.take(193) + " (copy)")
            .put("source", false).put("archived", false).put("version", 1)
            .put("sourceWorkoutId", source.getString("id"))
            .put("sourceWorkoutVersion", source.get("version"))
            .put("sourceWorkoutTitle", name)
            .put("sourceWorkoutReference", source.optJSONObject("domainMetadata")?.opt("sourceReference") ?: JSONObject.NULL)
        next.optJSONObject("domainMetadata")?.apply {
            put("source", "user"); put("parentId", source.getString("id"))
            put("ownerId", JSONObject.NULL); put("sourceReference", JSONObject.NULL); put("version", 1)
        }
        next.rows("sections").forEach { section ->
            section.put("id", UUID.randomUUID().toString())
            section.rows("exercises").forEach { it.put("id", UUID.randomUUID().toString()) }
        }
        return next
    }

    /** Milliseconds, including subsecond checkpoint precision; backward wall-clock changes add zero. */
    fun elapsed(session: JSONObject, nowMs: Long = System.currentTimeMillis()): Long {
        val base = session.nullableLong("elapsedMilliseconds") ?: 0L
        require(base >= 0) { "Invalid elapsed milliseconds." }
        if (session.opt("status") != "running" || !present(session.opt("anchor"))) return base
        val anchor = timestamp(session.getString("anchor"))
        val delta = if (nowMs <= anchor) 0L else try { Math.subtractExact(nowMs, anchor) } catch (_: ArithmeticException) { Long.MAX_VALUE }
        return if (delta > Long.MAX_VALUE - base) Long.MAX_VALUE else base + delta
    }

    /** Blank is unknown; -1 is invalid, so explicit zero remains distinct. */
    fun parseQuantity(text: String, scale: Long = 1): Long? {
        require(scale > 0) { "Scale must be positive." }
        if (text.isBlank()) return null
        val value = decimal(text) ?: return -1
        if (value.signum() < 0 || (scale == 1L && value.stripTrailingZeros().scale() > 0)) return -1
        return rounded(value.multiply(BigDecimal.valueOf(scale)))
    }

    fun parseLoad(text: String, unit: String): Long? {
        val factor = loadFactor(unit)
        if (text.isBlank()) return null
        val value = decimal(text) ?: return -1
        if (value.signum() < 0) return -1
        return rounded(value.multiply(factor))
    }

    fun displayLoad(grams: Long, unit: String): Double = grams.toDouble() / loadFactor(unit).toDouble()

    fun sectionDuration(section: JSONObject): Long? {
        val timing = optionalObject(section, "canonicalTiming") ?: return section.nullableLong("durationMs")
        val key = when (section.opt("format")) {
            "emom", "intervals", "tabata" -> "workMs"
            "forTime", "chipper" -> "timeCapMs"
            else -> "durationMs"
        }
        return timing.nullableLong(key)
    }

    private fun loadFactor(unit: String): BigDecimal = when (unit) {
        "kg" -> BigDecimal("1000")
        "lb" -> BigDecimal("453.59237")
        else -> throw IllegalArgumentException("Unsupported weight unit.")
    }
    private fun decimal(text: String): BigDecimal? {
        val normalized = text.trim().replace(',', '.')
        if (normalized.length > 200 || !Regex("[+\\-]?(?:\\d+(?:\\.\\d*)?|\\.\\d+)(?:[eE][+\\-]?\\d{1,4})?").matches(normalized)) return null
        return try { BigDecimal(normalized) } catch (_: NumberFormatException) { null }
    }
    private fun rounded(value: BigDecimal): Long = try {
        value.setScale(0, RoundingMode.HALF_UP).longValueExact()
    } catch (_: ArithmeticException) { -1L }

    private fun validateWorkout(workout: JSONObject, movementIds: Set<String>?, draft: Boolean = false) {
        id(workout, "id")
        quantity(workout, "version", min = 1, required = true)
        optionalId(workout, "sourceWorkoutId")
        quantity(workout, "sourceWorkoutVersion", min = 1)
        require(present(workout.opt("sourceWorkoutId")) == present(workout.opt("sourceWorkoutVersion"))) { "Incomplete source attribution." }
        text(workout, "name", 200, nonempty = !draft)
        text(workout, "notes", 10000)
        optionalChoice(workout, "scoring", scoring.toSet())
        val sections = workout.rows("sections")
        require(sections.size <= 100 && (draft || sections.isNotEmpty())) { "Add 1–100 sections." }
        val ids = HashSet<String>()
        optionalObject(workout, "domainMetadata")?.let { validateMetadata(it, workout.getString("id")) }
        val canonicalMovements = if (workout.has("domainMovements")) workout.rows("domainMovements") else emptyList()
        val canonicalIds = HashSet<String>()
        canonicalMovements.forEach {
            val movement = id(it, "id")
            require(canonicalIds.add(movement)) { "Duplicate canonical movement." }
            validateMovement(it, movement)
        }
        sections.forEach { section ->
            require(ids.add(id(section, "id"))) { "Duplicate section ID." }
            text(section, "name", 200, nonempty = !draft)
            text(section, "notes", 10000, optional = true)
            choice(section, "format", formats.toSet())
            val format = section.getString("format")
            quantity(section, "rounds", min = if (draft) 0 else 1, max = if (draft) MAX_QUANTITY else 10000)
            quantity(section, "durationMs", min = if (draft) 0 else 1, max = if (draft) MAX_QUANTITY else 86400000)
            quantity(section, "restMs", max = if (draft) MAX_QUANTITY else 86400000)
            val timing = optionalObject(section, "canonicalTiming")
            timing?.let {
                listOf("rounds", "durationMs", "workMs", "restMs", "timeCapMs").forEach { key ->
                    quantity(it, key, min = if (key == "restMs" || draft) 0 else 1)
                }
            }
            fun target(key: String, fallback: String): Long? =
                if (timing != null) timing.nullableLong(key) else section.nullableLong(fallback)
            if (!draft) {
                if (format == "amrap") require((target("durationMs", "durationMs") ?: 0) > 0) { "AMRAP needs a duration." }
                if (format in setOf("emom", "intervals", "tabata")) {
                    require((target("rounds", "rounds") ?: 0) > 0 && (target("workMs", "durationMs") ?: 0) > 0) { "Intervals need rounds and work." }
                    require(format == "emom" || target("restMs", "restMs") != null) { "Intervals need explicit rest (zero is valid)." }
                }
            }
            val exercises = section.rows("exercises")
            require(exercises.size <= 200 && (draft || format in setOf("notes", "free") || exercises.isNotEmpty())) { "Invalid exercise count." }
            require(draft || format != "notes" || exercises.isEmpty()) { "Notes cannot prescribe workload." }
            exercises.forEach { exercise ->
                require(ids.add(id(exercise, "id"))) { "Duplicate exercise ID." }
                val movementId = id(exercise, "movementId")
                text(exercise, "name", 200, nonempty = !draft)
                require(movementIds == null || movementId in movementIds) { "Unknown movement reference." }
                quantity(exercise, "reps", max = if (draft) MAX_QUANTITY else 100000)
                quantity(exercise, "loadGrams", max = if (draft) MAX_QUANTITY else 10000000)
                listOf("durationMs", "distanceMm", "calories").forEach { quantity(exercise, it) }
                optionalObject(exercise, "movement")?.let {
                    require(it.opt("id") == movementId) { "Mismatched embedded movement." }
                    validateMovement(it, movementId)
                }
            }
        }
        if (!draft) {
            val score = if (present(workout.opt("scoring"))) workout.getString("scoring") else "none"
            require(sections.any { supports(it.getString("format"), score) }) { "Scoring is incompatible with workout formats." }
        }
    }

    private fun supports(format: String, score: String): Boolean {
        if (score == "none" || format == "free") return true
        return score in when (format) {
            "strength", "emom" -> setOf("load", "reps", "passFail")
            "forTime", "chipper" -> setOf("time", "passFail")
            "amrap" -> setOf("roundsReps", "reps", "distance", "calories")
            "intervals", "tabata" -> setOf("time", "reps", "distance", "calories", "passFail")
            "maxEffort" -> setOf("load", "reps", "distance", "calories", "time")
            "cardio" -> setOf("time", "distance", "calories")
            else -> emptySet()
        }
    }

    private fun validateMetadata(metadata: JSONObject, ownerId: String) {
        optionalFlag(metadata, "incomplete")
        listOf("category", "source", "difficulty", "sourceReference", "benchmarkKey", "parentId", "ownerId").forEach {
            text(metadata, it, 10000, optional = true, nonempty = true)
        }
        require(metadata.opt("parentId") != ownerId) { "Workout cannot parent itself." }
        quantity(metadata, "version", min = 1)
        listOf("equipment", "tags").forEach { key -> stringList(metadata, key, nonempty = true) }
    }

    private fun validateMovement(movement: JSONObject, movementId: String, nameOverride: String? = null) {
        if (nameOverride == null) require(movement.opt("id") == movementId)
        val labels = movement.opt("labels")
        require(labels is JSONObject) { "Movement labels are required." }
        require(labels.length() > 0 || nameOverride != null)
        labels.keys().forEach { key ->
            require(key.isNotBlank())
            if (key != "en" || nameOverride == null) text(labels, key, 10000, nonempty = true)
        }
        choice(movement, "source", setOf("original", "user", "imported"))
        optionalFlag(movement, "bodyweight")
        text(movement, "category", 200, optional = true, nonempty = true)
        optionalChoice(movement, "defaultUnit", setOf("reps", "g", "kg", "lb", "ms", "s", "min", "mm", "m", "km", "calories", "rounds"))
        optionalChoice(movement, "loadType", setOf("external", "bodyweight", "assisted", "machine"))
        stringList(movement, "trackedMetrics", allowed = metrics.toSet(), nonempty = true, requireItems = true)
        listOf("parentId", "ownerId", "sourceReference").forEach { text(movement, it, 10000, optional = true, nonempty = true) }
        require(movement.opt("parentId") != movementId) { "Movement cannot parent itself." }
        require(movement.opt("bodyweight") != true || movement.opt("loadType") != "machine") { "Machine load cannot be bodyweight." }
    }

    private fun stringList(value: JSONObject, key: String, allowed: Set<String>? = null, nonempty: Boolean = false, requireItems: Boolean = false) {
        if (!present(value.opt(key))) return
        val items = value.opt(key)
        require(items is JSONArray && items.length() <= 10000) { "Invalid $key." }
        require(!requireItems || items.length() > 0) { "$key is required." }
        val seen = HashSet<String>()
        for (i in 0 until items.length()) {
            val item = items.opt(i)
            require(item is String && (!nonempty || item.isNotBlank()) && (allowed == null || item in allowed) && seen.add(item)) { "Invalid $key item." }
        }
    }

    private fun quantity(value: JSONObject, key: String, min: Long = 0, max: Long = MAX_QUANTITY, required: Boolean = false) {
        val number = value.nullableLong(key)
        require((number == null && !required) || (number != null && number in min..max)) { "Invalid integer quantity: $key." }
    }
    private fun text(value: JSONObject, key: String, max: Int, optional: Boolean = false, nonempty: Boolean = false) {
        val item = value.opt(key)
        if (optional && !present(item)) return
        require(item is String && item.length <= max && (!nonempty || item.isNotBlank())) { "Invalid text: $key." }
    }
    private fun id(value: JSONObject, key: String): String {
        val item = value.opt(key)
        require(item is String && uuid.matches(item)) { "$key must be a UUID." }
        return item
    }
    private fun optionalId(value: JSONObject, key: String) { if (present(value.opt(key))) id(value, key) }
    private fun flag(value: JSONObject, key: String) { require(value.opt(key) is Boolean) { "Invalid flag: $key." } }
    private fun optionalFlag(value: JSONObject, key: String) { if (present(value.opt(key))) flag(value, key) }
    private fun choice(value: JSONObject, key: String, choices: Set<String>) {
        val item = value.opt(key)
        require(item is String && item in choices) { "Invalid $key." }
    }
    private fun optionalChoice(value: JSONObject, key: String, choices: Set<String>) { if (present(value.opt(key))) choice(value, key, choices) }
    private fun optionalObject(value: JSONObject, key: String): JSONObject? {
        val item = value.opt(key)
        if (!present(item)) return null
        require(item is JSONObject) { "$key must be an object." }
        return item
    }
    private fun timestamp(text: String): Long = try {
        Instant.parse(text).toEpochMilli()
    } catch (_: Exception) {
        try { OffsetDateTime.parse(text).toInstant().toEpochMilli() } catch (_: Exception) {
            try { LocalDateTime.parse(text).toInstant(ZoneOffset.UTC).toEpochMilli() } catch (_: Exception) {
                throw IllegalArgumentException("Invalid timestamp.")
            }
        }
    }
    private fun date(value: JSONObject, key: String, required: Boolean = false) {
        if (!required && !present(value.opt(key))) return
        text(value, key, 100, nonempty = true)
        timestamp(value.getString(key))
    }
    private fun inspect(value: Any?, depth: Int = 0) {
        require(depth <= 64) { "Document is too deeply nested." }
        when (value) {
            is JSONObject -> value.keys().forEach { key ->
                require(key !in legacyFields && key != "elapsedSeconds") { "Display quantities are not valid in schema 2: $key." }
                inspect(value.opt(key), depth + 1)
            }
            is JSONArray -> for (i in 0 until value.length()) inspect(value.opt(i), depth + 1)
            is Double -> require(value.isFinite()) { "Non-finite quantity." }
            is Float -> require(value.isFinite()) { "Non-finite quantity." }
        }
    }
    private fun same(left: Any?, right: Any?): Boolean = when {
        left is JSONObject && right is JSONObject -> {
            val keys = left.keys().asSequence().toSet()
            keys == right.keys().asSequence().toSet() && keys.all { same(left.opt(it), right.opt(it)) }
        }
        left is JSONArray && right is JSONArray -> left.length() == right.length() && (0 until left.length()).all { same(left.opt(it), right.opt(it)) }
        left is Number && right is Number -> BigDecimal(left.toString()).compareTo(BigDecimal(right.toString())) == 0
        else -> left == right
    }

    private fun migrate(source: JSONObject): JSONObject {
        val schema = source.nullableLong("schemaVersion")
        if (schema == 2L) return source.copy()
        require(schema == null || schema == 1L) { "Unsupported legacy schema." }
        val ids = mutableMapOf("sample-w1" to SAMPLE_WORKOUT_ID, "sample-s1" to SAMPLE_SECTION_ID,
            "sample-e1" to exerciseId(0), "sample-e2" to exerciseId(1))
        movementNames.indices.forEach { ids["sample-m$it"] = movementId(it) }
        fun remap(raw: String): String {
            val value = raw.removePrefix("section:")
            return if (uuid.matches(value)) value else ids.getOrPut(value) { UUID.randomUUID().toString() }
        }
        fun convert(value: Any?): Any? = when (value) {
            is JSONArray -> JSONArray().apply { for (i in 0 until value.length()) put(convert(value.opt(i))) }
            is JSONObject -> JSONObject().apply {
                value.keys().forEach { key ->
                    val item = value.opt(key)
                    when {
                        key in legacyFields || key == "elapsedSeconds" -> {
                            if (key != "elapsedSeconds" || !value.has("elapsedMilliseconds")) {
                                val target = legacyFields[key] ?: "elapsedMilliseconds"
                                require(!value.has(target)) { "Mixed legacy and canonical quantities." }
                                if (!present(item)) {
                                    require(key != "elapsedSeconds")
                                    put(target, JSONObject.NULL)
                                } else {
                                    require(item is Number) { "Invalid legacy quantity." }
                                    val number = BigDecimal(item.toString())
                                    require(number.signum() >= 0)
                                    val scaled = rounded(number.multiply(BigDecimal("1000")))
                                    require(scaled >= 0) { "Legacy quantity overflow." }
                                    put(target, scaled)
                                }
                            }
                        }
                        key in setOf("id", "movementId", "exerciseId", "sectionId", "timerSectionId", "sourceWorkoutId", "parentId") && item is String -> put(key, remap(item))
                        key in setOf("reps", "rounds", "calories") && item is Number -> {
                            val number = BigDecimal(item.toString())
                            require(number.signum() >= 0)
                            put(key, try { number.longValueExact() } catch (_: ArithmeticException) { throw IllegalArgumentException("Legacy $key must be a whole number.") })
                        }
                        else -> put(key, convert(item) ?: JSONObject.NULL)
                    }
                }
                if (opt("sections") is JSONArray && opt("name") is String && !present(opt("version"))) put("version", 1)
            }
            else -> value
        }
        return (convert(source) as JSONObject).put("schemaVersion", 2)
    }
}

/** Android's JSONTokener accepts comments, unquoted keys and trailing commas; backups must not. */
private class StrictJson(private val source: String) {
    private var index = 0
    private var nodes = 0
    fun read(): Any {
        val result = value(0)
        whitespace()
        require(index == source.length) { "Trailing backup content." }
        return result
    }
    private fun whitespace() {
        while (index < source.length && source[index] in " \r\n\t") index++
    }
    private fun consume(character: Char): Boolean {
        whitespace()
        if (index >= source.length || source[index] != character) return false
        index++
        return true
    }
    private fun value(depth: Int): Any {
        require(depth <= 64 && ++nodes <= 1_000_000) { "Backup is too complex." }
        whitespace()
        require(index < source.length) { "Unexpected end of JSON." }
        return when (source[index]) {
            '{' -> {
                index++
                val result = JSONObject()
                if (!consume('}')) {
                    do {
                        whitespace()
                        val key = string()
                        require(!result.has(key)) { "Duplicate JSON key." }
                        require(consume(':')) { "Expected colon." }
                        result.put(key, value(depth + 1))
                    } while (consume(','))
                    require(consume('}')) { "Expected closing object." }
                }
                result
            }
            '[' -> {
                index++
                val result = JSONArray()
                if (!consume(']')) {
                    do { result.put(value(depth + 1)) } while (consume(','))
                    require(consume(']')) { "Expected closing array." }
                }
                result
            }
            '"' -> string()
            't' -> literal("true", true)
            'f' -> literal("false", false)
            'n' -> literal("null", JSONObject.NULL)
            else -> {
                val start = index
                while (index < source.length && source[index] !in " \r\n\t,]}") index++
                val token = source.substring(start, index)
                require(Regex("-?(?:0|[1-9]\\d*)(?:\\.\\d+)?(?:[eE][+\\-]?\\d+)?").matches(token)) { "Invalid JSON number." }
                if ('.' !in token && 'e' !in token && 'E' !in token) {
                    token.toLongOrNull() ?: throw IllegalArgumentException("Integer overflow.")
                } else {
                    (token.toDoubleOrNull() ?: throw IllegalArgumentException("Invalid JSON number.")).also { require(it.isFinite()) }
                }
            }
        }
    }
    private fun literal(token: String, value: Any): Any {
        require(source.startsWith(token, index)) { "Invalid JSON token." }
        index += token.length
        return value
    }
    private fun string(): String {
        require(index < source.length && source[index] == '"') { "Expected quoted JSON string." }
        val start = index++
        while (index < source.length) {
            val character = source[index++]
            require(character.code >= 32) { "Unescaped control character." }
            if (character == '"') return JSONTokener(source.substring(start, index)).nextValue() as String
            if (character == '\\') {
                require(index < source.length)
                val escape = source[index++]
                require(escape in "\"\\/bfnrtu") { "Invalid string escape." }
                if (escape == 'u') {
                    require(index + 4 <= source.length && source.substring(index, index + 4).all { it in "0123456789abcdefABCDEF" })
                    index += 4
                }
            }
        }
        throw IllegalArgumentException("Unterminated JSON string.")
    }
}
