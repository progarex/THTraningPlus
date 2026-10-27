package dev.trainingplus.feature.workouts

import dev.trainingplus.core.model.BlockResult
import dev.trainingplus.core.model.ClubLogoSnapshot
import dev.trainingplus.core.model.Division
import dev.trainingplus.core.model.LibraryJson
import dev.trainingplus.core.model.LibraryWorkout
import dev.trainingplus.core.model.LocalProfile
import dev.trainingplus.core.model.LogDraft
import dev.trainingplus.core.model.PerformedScore
import dev.trainingplus.core.model.Prescription
import dev.trainingplus.core.model.ScoreType
import dev.trainingplus.core.model.TrainingResult
import dev.trainingplus.core.model.WorkoutBlock
import dev.trainingplus.core.model.WorkoutFormat
import kotlinx.serialization.encodeToString
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Base64

class ClubExperienceTest {
    private val clubId = "c1c40526-b908-4f09-ac5e-682df787c812"
    private val wodId = "c1c40526-b908-4f09-ac5e-682df787c813"
    private val clubJson = """{"id":"$clubId","name":"Snapshot Club","city":"Madrid","description":"",
        "timeZone":"Europe/Madrid","isListed":true,"archived":false,"hasLogo":true,"version":"AAAAAAAAB1E="}"""
    private val workout =
        LibraryWorkout(
            "canonical-fran",
            "Fran",
            "BENCHMARK",
            blocks =
                listOf(
                    WorkoutBlock(WorkoutFormat.FOR_TIME, ScoreType.TIME, listOf(Prescription("thruster", reps = 21))),
                ),
            tags = emptyList(),
        )
    private val wodJson = """{"id":"$wodId","clubId":"$clubId","date":"2026-10-23","title":"Friday",
        "notes":"Coach notes","version":"AAAAAAAAB1I=","status":"PUBLISHED","workout":${LibraryJson.encodeToString(workout)}}"""

    @Test fun statusRequiresConfiguredSuccessfulBuildHandshakeButNotUserAuthentication() {
        var called = false
        val client =
            PasswordAccountClient(
                AccountTransport { method, path, body, authorization ->
                    called = true
                    assertEquals("GET", method)
                    assertEquals("/status", path)
                    assertNull(body)
                    assertNull(authorization)
                    AccountHttpResponse(200, """{"status":"ok","features":{"clubs":true}}""")
                },
            )
        val response = client.status()
        assertTrue(called)
        assertNull(client.account)
        assertTrue(ClubStatusState(true).received(response).visible)
        assertFalse(ClubStatusState(false).received(response).visible)
        assertEquals(listOf("home", "programs", "library", "history", "settings"), clubNavigationTargets(ClubStatusState(true)))
        assertEquals(
            listOf("home", "programs", "library", "history", "clubs", "settings"),
            clubNavigationTargets(ClubStatusState(true).received(response)),
        )
    }

    @Test fun navigationRetainsVerifiedTabOnFailuresAndHidesExplicitDisabled() {
        val enabled = AccountHttpResponse(200, """{"status":"ok","features":{"clubs":true}}""")
        val disabled = AccountHttpResponse(200, """{"status":"ok","features":{"clubs":false}}""")
        val verified = ClubStatusState(true).received(enabled)
        assertTrue(verified.live)
        listOf(0, 401, 403, 429, 503).forEach {
            val offline = verified.received(AccountHttpResponse(it))
            assertTrue(offline.visible)
            assertTrue("clubs" in clubNavigationTargets(offline))
            assertTrue(offline.failure)
            assertFalse(offline.live)
            assertFalse(ClubStatusState(true).received(AccountHttpResponse(it)).visible)
        }
        assertTrue(verified.received(AccountHttpResponse(200, "{}")).visible)
        assertFalse(
            ClubStatusState(true).received(
                AccountHttpResponse(
                    200,
                    """{"status":"ok","features":{"clubs":"true"}}""",
                ),
            ).visible,
        )
        assertFalse(verified.received(disabled).visible)
        assertFalse("clubs" in clubNavigationTargets(verified.received(disabled)))
        assertTrue(verified.received(disabled).disabled)
        assertFalse(verified.received(disabled).received(AccountHttpResponse(503)).visible)
        assertTrue(verified.received(disabled).received(enabled).visible)
    }

    @Test fun availabilitySurvivesOfflineRecreationButNeverLeaksAcrossBuildKeysVersionsOrEndpoints() {
        val values = mutableMapOf<String, Boolean>()
        val config = OnlineApiConfig("https://example.invalid/api/app/v1", "build-key")

        fun persistence(
            configuration: OnlineApiConfig = config,
            version: String = "1.0.0",
        ) = ClubStatusPersistence(configuration, { values[it] ?: false }, { key, value ->
            values[key] = value
            true
        }, version)
        val first = persistence()
        assertFalse(first.initial().visible)
        first.received(first.initial(), AccountHttpResponse(200, """{"status":"ok","features":{"clubs":true}}"""))
        val afterRestart = persistence()
        assertTrue(afterRestart.initial().visible)
        assertFalse(afterRestart.initial().live)
        assertTrue(afterRestart.received(afterRestart.initial(), AccountHttpResponse(503)).visible)
        assertFalse(persistence(config.copy(appKey = "another-key")).initial().visible)
        assertFalse(persistence(config.copy(baseUrl = "https://another.invalid/api/app/v1")).initial().visible)
        assertFalse(persistence(version = "2.0.0").initial().visible)
        afterRestart.received(afterRestart.initial(), AccountHttpResponse(200, """{"status":"ok","features":{"clubs":false}}"""))
        assertFalse(persistence().initial().visible)
        val failedWrite = ClubStatusPersistence(config, { false }, { _, _ -> false })
        assertTrue(
            failedWrite.received(
                failedWrite.initial(),
                AccountHttpResponse(200, """{"status":"ok","features":{"clubs":true}}"""),
            ).failure,
        )
    }

    @Test fun parsesClubLogoMetadataAndPublishedApprovedFeedWithoutAttributionGuessing() {
        val club = PublicClubCodec.detail(clubJson)
        assertTrue(club.hasLogo)
        assertEquals("AAAAAAAAB1E=", club.version)
        val page =
            ClubWodCodec.page(
                """{"items":[$wodJson,${wodJson.replace("\"PUBLISHED\"", "\"DRAFT\"")}],"nextCursor":null}""",
                clubId,
                "2026-10-20",
                "2026-10-25",
            )
        assertEquals(1, page.items.size)
        assertNull(page.items.single().workout.clubProvenance)
        val noLogoClub = club.copy(hasLogo = false)
        val attributed = page.items.single().forLogging(noLogoClub, null)
        assertNotEquals(workout.id, attributed.id)
        assertEquals(workout.id, attributed.clubProvenance?.sourceWorkoutId)
        assertEquals(wodId, attributed.clubProvenance?.wodId)
        assertNull(workout.clubProvenance)
    }

    @Test fun hasLogoCannotSilentlyBecomeInitialsWhenLoggingAndIdentityMustMatch() {
        val club = PublicClubCodec.detail(clubJson)
        val wod = ClubWodCodec.page("""{"items":[$wodJson],"nextCursor":null}""", clubId, "2026-10-23", "2026-10-23").items.single()
        assertTrue(runCatching { wod.forLogging(club, null) }.isFailure)
        assertTrue(runCatching { wod.forLogging(club.copy(id = wodId), null) }.isFailure)
        val bytes = "RIFFxxxxWEBPfixture".toByteArray()
        val snapshot = ClubLogoSnapshot(Base64.getEncoder().encodeToString(bytes))
        val attributed = wod.forLogging(club, snapshot)
        assertEquals(snapshot, attributed.clubProvenance?.logoSnapshot)
        assertEquals("/clubs/$clubId/logo", attributed.clubProvenance?.logoReference)
        assertEquals(club.version, attributed.clubProvenance?.clubVersion)
    }

    @Test fun provenanceAndPrivateLogoBytesRoundTripDraftResultAndExportWithoutDatabaseMigration() {
        val club = PublicClubCodec.detail(clubJson)
        val wod = ClubWodCodec.page("""{"items":[$wodJson],"nextCursor":null}""", clubId, "2026-10-23", "2026-10-23").items.single()
        val snapshot = ClubLogoSnapshot(Base64.getEncoder().encodeToString("RIFFxxxxWEBPfixture".toByteArray()))
        val attributed = wod.forLogging(club, snapshot)
        val draft = LogDraft(attributed, date = "2026-10-23")
        assertEquals(draft, LibraryJson.decodeFromString<LogDraft>(LibraryJson.encodeToString(draft)))
        val result =
            TrainingResult(
                "result",
                attributed,
                LocalProfile("Local Athlete"),
                listOf(BlockResult(PerformedScore.Time(120), Division.RX)),
                draft.date,
                100L,
            )
        val restored = LibraryJson.decodeFromString<TrainingResult>(LibraryJson.encodeToString(result))
        assertEquals(result, restored)
        assertEquals(snapshot, restored.clubProvenance?.logoSnapshot)
        val exported = LocalDataExporter().assemble(null, listOf(result), emptyList())
        assertTrue(exported.contains(snapshot.base64))
        assertTrue(exported.contains("Snapshot Club"))
        assertFalse(LocalDataExporter().assemble(null, emptyList(), emptyList()).contains(snapshot.base64))
        assertTrue(runCatching { result.copy(clubProvenance = null) }.isFailure)
        assertTrue(runCatching { draft.copy(clubProvenance = null) }.isFailure)
        assertNull(LogDraft(workout, date = draft.date).clubProvenance)
        val legacyLocal =
            LibraryJson.encodeToString(LogDraft(workout, date = draft.date))
                .replace(",\"clubProvenance\":null", "")
        assertNull(LibraryJson.decodeFromString<LogDraft>(legacyLocal).clubProvenance)
    }

    @Test fun invalidDatesCrossClubAndMalformedResponsesAreNotEmptySuccess() {
        assertTrue(runCatching { ClubWodCodec.path(clubId, "2026-10-23", "2026-12-01") }.isFailure)
        assertTrue(runCatching { ClubWodCodec.path(clubId, "2026-10-24", "2026-10-23") }.isFailure)
        assertTrue(runCatching { ClubWodCodec.path("../me", "2026-10-23", "2026-10-23") }.isFailure)
        assertTrue(runCatching { ClubWodCodec.page("{}", clubId, "2026-10-23", "2026-10-23") }.isFailure)
        assertTrue(
            runCatching {
                ClubWodCodec.page("""{"items":[$wodJson],"nextCursor":null}""", wodId, "2026-10-23", "2026-10-23")
            }.isFailure,
        )
        val today = ClubWodCodec.today("""{"club":$clubJson,"date":"2026-10-23","items":[$wodJson]}""")
        assertEquals(clubId, today.club?.id)
        assertEquals(1, today.items.size)
        assertEquals(clubId, PublicClubCodec.detail(clubJson.replace("\"isListed\":true", "\"isListed\":false")).id)
        assertNull(ClubWodCodec.today("""{"club":null,"date":null,"items":[]}""").club)
        assertTrue(runCatching { ClubWodCodec.today("""{"club":null,"date":null,"items":[$wodJson]}""") }.isFailure)
    }
}
