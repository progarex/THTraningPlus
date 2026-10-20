package dev.trainingplus.domain

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.time.Instant
import java.util.UUID

class JournalTest {
    private fun fresh() = Journal.initialData()
    private fun workout(data: JSONObject) = data.rows("workouts").first()
    private fun section(workout: JSONObject) = workout.rows("sections").first()
    private fun exercise(workout: JSONObject) = section(workout).rows("exercises").first()
    private fun rejected(action: () -> Unit) {
        try {
            action()
        } catch (_: Exception) {
            return
        }
        fail("Expected invalid input to be rejected")
    }
    private fun editable(data: JSONObject): JSONObject = Journal.duplicateWorkout(workout(data)).also {
        data.getJSONArray("workouts").put(it)
    }
    private fun session(data: JSONObject, template: JSONObject = workout(data)): JSONObject = JSONObject()
        .put("id", UUID.randomUUID().toString())
        .put("snapshot", template.copy())
        .put("status", "running")
        .put("variant", "rx")
        .put("startedAt", "2026-10-20T10:00:00.000Z")
        .put("anchor", "2026-10-20T10:00:00.000Z")
        .put("endedAt", JSONObject.NULL)
        .put("elapsedMilliseconds", 10500)
        .put("logs", JSONArray())
        .also { data.getJSONArray("sessions").put(it) }
    private fun actual(session: JSONObject): JSONObject {
        val snapshot = session.getJSONObject("snapshot")
        return JSONObject().put("id", UUID.randomUUID().toString())
            .put("sectionId", section(snapshot).getString("id"))
            .put("exerciseId", exercise(snapshot).getString("id"))
            .put("reps", 6).put("loadGrams", 20000).put("durationMs", JSONObject.NULL)
            .put("completed", true).also { session.getJSONArray("logs").put(it) }
    }

    @Test fun starterHasExactFlutterIdsAndIsFreshEachTime() {
        val data = fresh()
        Journal.validate(data)
        assertEquals(2L, data.nullableLong("schemaVersion"))
        assertEquals(6, data.rows("movements").size)
        assertEquals(1, data.rows("workouts").size)
        assertEquals("33333333-3333-4333-8333-333333333333", workout(data).getString("id"))
        assertEquals("11111111-1111-4111-8111-000000000001", exercise(workout(data)).getString("movementId"))
        assertEquals("22222222-2222-4222-8222-000000000001", exercise(workout(data)).getString("id"))
        workout(data).put("name", "Changed")
        assertEquals("Everyday foundation", workout(fresh()).getString("name"))
    }

    @Test fun backupRoundTripPreservesNullZeroAndUnknownMetadata() {
        val data = fresh()
        val copy = editable(data)
        exercise(copy).put("reps", JSONObject.NULL).put("loadGrams", 0)
        copy.put("domainMetadata", JSONObject().put("category", "conditioning")
            .put("tags", JSONArray().put("offline")).put("futureField", JSONObject().put("exact", 12345)))
        data.put("futureField", JSONArray().put("kept"))
        val restored = Journal.decodeBackup(Journal.encodeBackup(data))
        val restoredCopy = restored.rows("workouts").last()
        assertNull(exercise(restoredCopy).nullableLong("reps"))
        assertEquals(0L, exercise(restoredCopy).nullableLong("loadGrams"))
        assertEquals(12345, restoredCopy.getJSONObject("domainMetadata").getJSONObject("futureField").getInt("exact"))
        assertEquals("kept", restored.getJSONArray("futureField").getString(0))
        restoredCopy.put("name", "Independent")
        assertNotEquals("Independent", copy.getString("name"))
    }

    @Test fun originalsAreReadOnlyAtEveryBoundary() {
        for (mutate in listOf<(JSONObject) -> Unit>(
            { workout(it).put("name", "Changed") },
            { workout(it).put("archived", true) },
            { it.rows("movements").first().put("custom", true) },
            { it.getJSONArray("workouts").remove(0) },
            { it.getJSONArray("movements").remove(0) }
        )) {
            val data = fresh()
            mutate(data)
            rejected { Journal.validate(data) }
            rejected { Journal.encodeBackup(data) }
            rejected { Journal.decodeBackup(JSONObject().put("format", "training-plus-backup").put("version", 2).put("data", data).toString()) }
        }
    }

    @Test fun duplicateIsDeepWithNewIdsAndSourceAttribution() {
        val source = workout(fresh())
        val before = source.toString()
        val copy = Journal.duplicateWorkout(source)
        assertEquals(before, source.toString())
        assertNotEquals(source.getString("id"), copy.getString("id"))
        assertNotEquals(section(source).getString("id"), section(copy).getString("id"))
        assertNotEquals(exercise(source).getString("id"), exercise(copy).getString("id"))
        assertEquals(source.getString("id"), copy.getString("sourceWorkoutId"))
        assertEquals(1L, copy.nullableLong("sourceWorkoutVersion"))
        assertEquals("Everyday foundation (copy)", copy.getString("name"))
        assertFalse(copy.getBoolean("source"))
        assertFalse(copy.getBoolean("archived"))
        exercise(copy).put("reps", 99)
        assertEquals(10L, exercise(source).nullableLong("reps"))
    }

    @Test fun duplicateRetainsMetadataButResetsOwnership() {
        val source = Journal.duplicateWorkout(workout(fresh()))
        source.put("domainMetadata", JSONObject().put("source", "imported").put("ownerId", "owner")
            .put("sourceReference", "fixture:workout").put("benchmarkKey", "benchmark"))
        val copy = Journal.duplicateWorkout(source)
        val metadata = copy.getJSONObject("domainMetadata")
        assertEquals("benchmark", metadata.getString("benchmarkKey"))
        assertEquals("user", metadata.getString("source"))
        assertEquals(source.getString("id"), metadata.getString("parentId"))
        assertTrue(metadata.isNull("ownerId"))
        assertTrue(metadata.isNull("sourceReference"))
        assertEquals("fixture:workout", copy.getString("sourceWorkoutReference"))
    }

    @Test fun quantityParsingUsesCanonicalIntegers() {
        assertNull(Journal.parseQuantity(" "))
        assertNull(Journal.parseLoad("", "kg"))
        assertEquals(0L, Journal.parseQuantity("0"))
        assertEquals(12345L, Journal.parseQuantity("12,345", 1000))
        assertEquals(12346L, Journal.parseQuantity("12.3455", 1000))
        assertEquals(1000L, Journal.parseQuantity("1e3"))
        for (invalid in listOf("-1", "0.5", "NaN", "Infinity", "garbage", "9223372036854775808", "1e9999")) {
            assertEquals(invalid, -1L, Journal.parseQuantity(invalid))
        }
        assertEquals(-1L, Journal.parseLoad("NaN", "kg"))
        assertEquals(-1L, Journal.parseLoad("-2", "lb"))
        assertEquals(20000L, Journal.parseLoad("20", "kg"))
        assertEquals(454L, Journal.parseLoad("1", "lb"))
        rejected { Journal.parseQuantity("1", 0) }
        rejected { Journal.displayLoad(1000, "stone") }
    }

    @Test fun weightConversionIsReversibleAtGramPrecision() {
        for (unit in listOf("kg", "lb")) for (grams in listOf(0L, 1L, 42123L, 10000000L)) {
            assertEquals(grams, Journal.parseLoad(Journal.displayLoad(grams, unit).toString(), unit))
        }
    }

    @Test fun elapsedUsesMillisecondsAndDoesNotAdvancePausedOrBackwardClock() {
        val data = fresh()
        val current = session(data)
        val now = Instant.parse("2026-10-20T10:00:00Z").toEpochMilli()
        assertEquals(10750L, Journal.elapsed(current, now + 250))
        assertEquals(17500L, Journal.elapsed(current, now + 7000))
        assertEquals(10500L, Journal.elapsed(current, now - 1000))
        current.put("status", "paused")
        assertEquals(10500L, Journal.elapsed(current, now + 3600000))
        current.put("anchor", JSONObject.NULL)
        assertEquals(10500L, Journal.elapsed(current, now))
    }

    @Test fun sessionSnapshotDoesNotTrackTemplateChanges() {
        val data = fresh()
        val template = editable(data)
        val current = session(data, template)
        actual(current)
        template.put("name", "Changed later")
        exercise(template).put("reps", 99)
        assertNotEquals("Changed later", current.getJSONObject("snapshot").getString("name"))
        assertEquals(10L, exercise(current.getJSONObject("snapshot")).nullableLong("reps"))
        Journal.validate(data)
    }

    @Test fun actualsRequirePositiveCompletedQuantitiesAndValidSnapshotReferences() {
        val data = fresh()
        val log = actual(session(data))
        Journal.validate(data)
        log.put("reps", 0).put("loadGrams", 0)
        rejected { Journal.validate(data) }
        log.put("completed", false)
        Journal.validate(data)
        log.put("durationMs", 1.5)
        rejected { Journal.validate(data) }
        log.put("durationMs", JSONObject.NULL).put("sectionId", UUID.randomUUID().toString())
        rejected { Journal.validate(data) }
    }

    @Test fun sessionStatusesDatesAndSingleActiveSessionAreValidated() {
        val data = fresh()
        val current = session(data)
        Journal.validate(data)
        current.put("anchor", JSONObject.NULL)
        rejected { Journal.validate(data) }
        current.put("status", "paused")
        Journal.validate(data)
        session(data)
        rejected { Journal.validate(data) }
        current.put("status", "finished")
        Journal.validate(data)
        current.put("startedAt", "not a date")
        rejected { Journal.validate(data) }
    }

    @Test fun timersAndActualIdsMustBelongToTheSnapshot() {
        val data = fresh()
        val current = session(data)
        val log = actual(current)
        current.put("timerSectionId", Journal.SAMPLE_SECTION_ID).put("timerStartedElapsedMs", 1000)
        Journal.validate(data)
        current.put("timerSectionId", UUID.randomUUID().toString())
        rejected { Journal.validate(data) }
        current.put("timerSectionId", Journal.SAMPLE_SECTION_ID)
        current.getJSONArray("logs").put(log.copy())
        rejected { Journal.validate(data) }
    }

    @Test fun timerRecoveryRequiresCanonicalTrustedTimeAndPausedCheckpoint() {
        val data = fresh()
        val current = session(data)
        val recovery = JSONObject().put("reason", "wallClockJump").put("trustedElapsedMs", 10750)
        current.put("timerRecovery", recovery)
        rejected { Journal.validate(data) }
        current.put("status", "paused").put("anchor", JSONObject.NULL)
        Journal.validate(data)
        val restored = Journal.decodeBackup(Journal.encodeBackup(data)).rows("sessions").single()
        assertEquals(10750L, restored.getJSONObject("timerRecovery").nullableLong("trustedElapsedMs"))
        recovery.put("trustedElapsedMs", 1.5)
        rejected { Journal.validate(data) }
        recovery.put("trustedElapsedMs", -1)
        rejected { Journal.validate(data) }
        recovery.put("trustedElapsedMs", 0).put("reason", "unknown")
        rejected { Journal.validate(data) }
        current.put("timerRecovery", JSONObject.NULL)
        rejected { Journal.validate(data) }
        current.put("timerRecovery", "wallClockJump")
        rejected { Journal.validate(data) }
    }

    @Test fun sectionTimerUsesCanonicalTimingWithoutInventingLegacyFallback() {
        for ((format, field) in listOf("intervals" to "workMs", "forTime" to "timeCapMs", "cardio" to "durationMs")) {
            val data = fresh()
            val copy = editable(data)
            val section = section(copy)
            section.put("format", format).put("durationMs", JSONObject.NULL)
            section.put("canonicalTiming", JSONObject().put("rounds", 3).put("restMs", 0).put(field, 2345))
            val current = session(data, copy)
            current.put("timerSectionId", section.getString("id")).put("timerStartedElapsedMs", 1000)
            Journal.validate(data)
            assertEquals(2345L, Journal.sectionDuration(section))
            val snapshotSection = section(current.getJSONObject("snapshot"))
            snapshotSection.getJSONObject("canonicalTiming").put(field, JSONObject.NULL)
            snapshotSection.put("durationMs", 600000)
            assertNull(Journal.sectionDuration(snapshotSection))
            rejected { Journal.validate(data) }
        }
    }

    @Test fun freeSectionCanLogMeasuredEffortWithoutPrescription() {
        val data = fresh()
        val template = editable(data)
        section(template).put("format", "free").put("exercises", JSONArray())
        val current = session(data, template)
        val sectionId = section(template).getString("id")
        current.getJSONArray("logs").put(JSONObject().put("id", UUID.randomUUID().toString())
            .put("sectionId", sectionId).put("exerciseId", sectionId)
            .put("durationMs", 12345).put("completed", true))
        Journal.validate(data)
    }

    @Test fun allElevenFormatsAndTheirScoringAreSupported() {
        assertEquals(11, Journal.formats.size)
        for (format in Journal.formats) {
            val data = fresh()
            val copy = editable(data)
            section(copy).put("format", format)
            if (format == "notes") section(copy).put("exercises", JSONArray())
            Journal.validate(data)
        }
        val data = fresh()
        editable(data).put("scoring", "load")
        rejected { Journal.validate(data) }
    }

    @Test fun timingNeedsExplicitRestAndCanonicalTimingRemainsPrecise() {
        val data = fresh()
        val copy = editable(data)
        val section = section(copy).put("format", "intervals")
        section.remove("restMs")
        rejected { Journal.validate(data) }
        section.put("restMs", 0)
        Journal.validate(data)
        section.put("canonicalTiming", JSONObject().put("rounds", 3).put("workMs", 2345).put("restMs", 765))
        Journal.validate(data)
        val restored = Journal.decodeBackup(Journal.encodeBackup(data))
        assertEquals(2345L, section(restored.rows("workouts").last()).getJSONObject("canonicalTiming").nullableLong("workMs"))
    }

    @Test fun draftAllowsIncompleteFieldsButNotInvalidQuantitiesOrSampleEditing() {
        val data = fresh()
        val draft = Journal.duplicateWorkout(workout(data))
        draft.put("name", "")
        section(draft).put("name", "").put("durationMs", 0)
        exercise(draft).put("name", "")
        data.getJSONArray("drafts").put(draft)
        Journal.validate(data)
        exercise(draft).put("reps", 1.5)
        rejected { Journal.validate(data) }
        exercise(draft).put("reps", 0)
        draft.put("id", Journal.SAMPLE_WORKOUT_ID)
        rejected { Journal.validate(data) }
    }

    @Test fun collectionIdsFlagsGraphAndPreferencesAreChecked() {
        val mutations = listOf<(JSONObject) -> Unit>(
            { it.getJSONArray("movements").put(it.rows("movements").first().copy()) },
            { editable(it).let { copy -> exercise(copy).put("movementId", UUID.randomUUID().toString()) } },
            { editable(it).put("source", "false") },
            { it.getJSONObject("preferences").put("unit", "stone") },
            { editable(it).let { copy -> exercise(copy).put("id", section(copy).getString("id")) } },
            { editable(it).put("sourceWorkoutVersion", JSONObject.NULL) },
            { editable(it).let { copy -> exercise(copy).put("loadGrams", 10000001) } },
            { editable(it).let { copy -> section(copy).put("durationMs", 86400001) } },
            { editable(it).put("name", "a".repeat(201)) },
            { it.put("legacy", JSONObject().put("loadKg", 10)) },
            { it.put("sessions", JSONArray().put(1)) }
        )
        mutations.forEach { mutate -> fresh().also { mutate(it); rejected { Journal.validate(it) } } }
    }

    @Test fun strictBackupReaderRejectsLenientJsonAndUnknownVersions() {
        val valid = Journal.encodeBackup(fresh())
        for (invalid in listOf(
            valid + " trailing",
            valid.replaceFirst("\"format\"", "format"),
            valid.replaceFirst("\"format\"", "'format'"),
            valid.replaceFirst("{", "{/*comment*/"),
            valid.replaceFirst("{", "{\"format\":\"training-plus-backup\","),
            valid.replaceFirst("\"version\": 2", "\"version\": 2.0"),
            valid.replaceFirst("\"version\": 2", "\"version\": 99"),
            valid.dropLast(1) + ",}",
            "[1,2,3]", "null", "{\"format\":\"training-plus-backup\",\"version\":2,\"data\":null}",
            "{\"bad\":\"\\x\"}", "{\"bad\":01}", "{\"bad\":NaN}"
        )) rejected { Journal.decodeBackup(invalid) }
    }

    @Test fun backupSizeAndNestingAreBounded() {
        rejected { Journal.decodeBackup(" ".repeat(20 * 1024 * 1024 + 1)) }
        rejected { Journal.decodeBackup("[".repeat(66) + "0" + "]".repeat(66)) }
        val data = fresh()
        var node = data
        repeat(66) {
            val next = JSONObject()
            node.put("nested", next)
            node = next
        }
        rejected { Journal.validate(data) }
    }

    @Test fun legacyBackupMigratesIdsReferencesAndExactDisplayQuantities() {
        val legacy = legacy(fresh())
        val sessions = legacy.getJSONArray("sessions")
        sessions.put(JSONObject().put("id", "old-session")
            .put("snapshot", legacy.rows("workouts").first().copy())
            .put("status", "paused").put("variant", "rx")
            .put("startedAt", "2026-10-20T10:00:00.000Z")
            .put("anchor", JSONObject.NULL).put("elapsedSeconds", 10.5)
            .put("timerSectionId", "section:sample-s1").put("timerStartedElapsed", 1)
            .put("logs", JSONArray().put(JSONObject().put("id", "old-log")
                .put("sectionId", "sample-s1").put("exerciseId", "sample-e1")
                .put("loadKg", 20).put("durationSeconds", 12.345).put("distanceMeters", 1500.5)
                .put("reps", 6.0).put("completed", true))))
        val restored = Journal.decodeBackup(JSONObject().put("format", "training-plus-backup").put("version", 1).put("data", legacy).toString())
        val current = restored.rows("sessions").single()
        val log = current.rows("logs").single()
        assertEquals(Journal.SAMPLE_WORKOUT_ID, current.getJSONObject("snapshot").getString("id"))
        assertEquals(Journal.SAMPLE_SECTION_ID, current.getString("timerSectionId"))
        assertEquals(10500L, current.nullableLong("elapsedMilliseconds"))
        assertEquals(1000L, current.nullableLong("timerStartedElapsedMs"))
        assertEquals(20000L, log.nullableLong("loadGrams"))
        assertEquals(12345L, log.nullableLong("durationMs"))
        assertEquals(1500500L, log.nullableLong("distanceMm"))
        assertEquals(6L, log.nullableLong("reps"))
    }

    @Test fun malformedLegacyQuantitiesAreRejectedWithoutMutatingInput() {
        val legacy = legacy(fresh())
        val before = legacy.toString()
        exercise(workout(legacy)).put("loadKg", -1)
        rejected { Journal.decodeBackup(JSONObject().put("format", "training-plus-backup").put("version", 1).put("data", legacy).toString()) }
        exercise(workout(legacy)).put("loadKg", 0)
        assertEquals(before, legacy.toString())
    }

    @Test fun extensionsPreserveNullAndRejectStringOrFractionIntegers() {
        val value = JSONObject().put("null", JSONObject.NULL).put("zero", 0).put("fraction", 1.5).put("string", "1")
        assertNull(value.nullableLong("missing"))
        assertNull(value.nullableLong("null"))
        assertEquals(0L, value.nullableLong("zero"))
        rejected { value.nullableLong("fraction") }
        rejected { value.nullableLong("string") }
        rejected { value.rows("missing") }
        assertTrue(value.copy().isNull("null"))
    }

    private fun legacy(current: JSONObject): JSONObject {
        val ids = mutableMapOf(Journal.SAMPLE_WORKOUT_ID to "sample-w1", Journal.SAMPLE_SECTION_ID to "sample-s1")
        current.rows("movements").forEachIndexed { i, movement -> ids[movement.getString("id")] = "sample-m$i" }
        section(workout(current)).rows("exercises").forEachIndexed { i, exercise -> ids[exercise.getString("id")] = "sample-e${i + 1}" }
        fun convert(value: Any?): Any? = when (value) {
            is JSONArray -> JSONArray().apply { for (i in 0 until value.length()) put(convert(value.opt(i))) }
            is JSONObject -> JSONObject().apply {
                value.keys().forEach { key ->
                    val item = value.opt(key)
                    when {
                        key == "schemaVersion" || (key == "version" && value.has("sections")) -> Unit
                        key in setOf("id", "movementId", "exerciseId", "sectionId") && item is String -> put(key, ids[item] ?: item)
                        key in setOf("loadGrams", "durationMs", "restMs", "distanceMm") -> {
                            val old = when (key) {
                                "loadGrams" -> "loadKg"
                                "durationMs" -> if (value.has("exercises")) "seconds" else "durationSeconds"
                                "restMs" -> "restSeconds"
                                else -> "distanceMeters"
                            }
                            put(old, if (item is Number) item.toDouble() / 1000 else JSONObject.NULL)
                        }
                        else -> put(key, convert(item))
                    }
                }
            }
            else -> value
        }
        return convert(current) as JSONObject
    }
}
