package dev.trainingplus

import android.os.Bundle
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.text.AnnotatedString
import androidx.lifecycle.ViewModelProvider
import androidx.test.platform.app.InstrumentationRegistry
import dev.trainingplus.core.database.AppSettingsRow
import dev.trainingplus.core.database.JournalDatabase
import dev.trainingplus.core.database.LocalProfileRow
import dev.trainingplus.core.model.ClubProvenance
import dev.trainingplus.core.model.LibraryJson
import dev.trainingplus.core.model.LogDraft
import dev.trainingplus.core.model.ScoreDraft
import dev.trainingplus.core.model.ScoreType
import dev.trainingplus.core.model.TrainingResult
import dev.trainingplus.feature.share.AspectRatio
import dev.trainingplus.feature.share.Background
import dev.trainingplus.feature.share.ClubLogoImages
import dev.trainingplus.feature.share.ShareCardData
import dev.trainingplus.feature.share.ShareCardRenderer
import dev.trainingplus.feature.share.ShareLayout
import dev.trainingplus.feature.workouts.LibraryViewModel
import dev.trainingplus.feature.workouts.OnlineAccountState
import dev.trainingplus.feature.workouts.OnlineAccountViewModel
import dev.trainingplus.feature.workouts.OnlineAccounts
import dev.trainingplus.feature.workouts.PublicClubCodec
import dev.trainingplus.feature.workouts.PublicClubTransport
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource

/**
 * Explicit opt-in only (`-e liveMemberWod true`) with an existing, already approved sample member supplied as
 * `liveMemberUsername`/`liveMemberPassword` instrumentation arguments (pass them through Gradle properties or the
 * environment, never on a logged command line). Signs in through the native account UI, opens the approved club,
 * asserts approved membership, the authenticated logo and the published WOD feed, logs one published WOD as a
 * disposable local result, verifies its persisted club provenance and private logo snapshot, reopens the share
 * Studio for it with airplane mode enabled, renders the branded card offline, deletes the result and signs out.
 * The online account is not modified.
 */
class LiveClubMemberWodTest {
    private val arguments = InstrumentationRegistry.getArguments()

    @get:Rule(order = 0)
    val liveGuard = object : ExternalResource() {
        override fun before() {
            assumeTrue("Live member WOD acceptance requires liveMemberWod=true", arguments.getString("liveMemberWod") == "true")
        assumeTrue("Online features are disabled in this build", dev.trainingplus.core.featureflags.FeatureFlags.ONLINE_ENABLED)
            // AGP reinstalls the instrumented app per run; seed a minimal local profile only when none exists.
            val database = JournalDatabase.open(InstrumentationRegistry.getInstrumentation().targetContext)
            try {
                if (database.settings().read() == null) {
                    database.settings().write(AppSettingsRow(payload = """{"unit":"kg","theme":"dark","locale":"en"}"""))
                }
                if (database.training().profile() == null) {
                    database.training().saveProfile(LocalProfileRow(payload = """{"name":"Live QA athlete"}"""))
                }
            } finally {
                database.close()
            }
        }
    }

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<MainActivity>()

    private fun present(tag: String) = compose.onAllNodes(hasTestTag(tag))
        .fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty()

    private fun tagPrefix(prefix: String) = SemanticsMatcher("testTag starts with $prefix") {
        it.config.getOrNull(SemanticsProperties.TestTag)?.startsWith(prefix) == true
    }

    private fun tagPrefixCount(prefix: String) =
        compose.onAllNodes(tagPrefix(prefix)).fetchSemanticsNodes(atLeastOneRootRequired = false).size

    private fun waitFor(tag: String) = compose.waitUntil(45_000) { present(tag) }

    private fun accountModel() = ViewModelProvider(compose.activity)[OnlineAccountViewModel::class.java]

    private fun libraryModel() = ViewModelProvider(compose.activity)[LibraryViewModel::class.java]

    private fun shell(command: String) {
        InstrumentationRegistry.getInstrumentation().uiAutomation.executeShellCommand(command).close()
    }

    /** Minimal valid score per block so any published WOD shape can be saved without guessing UI field labels. */
    private fun minimalScores(draft: LogDraft): LogDraft = draft.copy(
        blocks = draft.workout.blocks.mapIndexed { index, block ->
            val raw = draft.blocks[index]
            val rows = raw.rows.size.takeIf { it > 0 } ?: block.rounds ?: 1
            when (block.effectiveScoreType) {
                ScoreType.TIME -> raw.copy(primary = "1000")
                ScoreType.TIME_OR_REPS -> raw.copy(finished = false, primary = "10")
                ScoreType.ROUNDS_REPS -> raw.copy(primary = "1", secondary = "0")
                ScoreType.ROUNDS -> raw.copy(primary = "0")
                ScoreType.REPS, ScoreType.CALORIES -> raw.copy(primary = "10")
                ScoreType.LOAD -> raw.copy(primary = "50")
                ScoreType.LOAD_SETS -> raw.copy(rows = List(rows) { "50" })
                ScoreType.DISTANCE -> raw.copy(primary = "1000", distanceUnit = "m")
                ScoreType.DISTANCE_TIME -> raw.copy(primary = "1000", secondary = "500", distanceUnit = "m")
                ScoreType.EACH_ROUND_REPS -> raw.copy(rows = List(rows) { "10" })
                ScoreType.EACH_ROUND_TIME -> raw.copy(rows = List(rows) { "100" })
                ScoreType.COMPLETION -> raw.copy(finished = true)
            }.copy(division = dev.trainingplus.core.model.Division.RX, modifications = "")
        },
    )

    private fun storedResult(id: String): TrainingResult? {
        val database = JournalDatabase.open(InstrumentationRegistry.getInstrumentation().targetContext)
        return try {
            database.training().results().firstOrNull { it.id == id }?.let { LibraryJson.decodeFromString<TrainingResult>(it.payload) }
        } finally {
            database.close()
        }
    }

    /** Pixels differing between branded and unbranded static renders inside the club brand slot. */
    private fun brandSlotDifference(result: TrainingResult, provenance: ClubProvenance): Int {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        fun card(club: ClubProvenance?) = ShareCardRenderer.render(
            context, ShareCardData(result.workout.name, result.date, "QA", clubProvenance = club),
            Background(), AspectRatio.SQUARE, ShareLayout.SCORE_HERO,
        )
        val branded = card(provenance)
        val plain = card(null)
        return try {
            val left = (branded.width * .48f).toInt()
            val top = branded.height - 150
            (left until left + 64).sumOf { x -> (top until top + 64).count { y -> branded.getPixel(x, y) != plain.getPixel(x, y) } }
        } finally {
            branded.recycle()
            plain.recycle()
        }
    }

    private fun accountState(): OnlineAccountState {
        var state = OnlineAccountState()
        compose.runOnIdle { state = accountModel().state.value }
        return state
    }

    private fun waitAccount(signedIn: Boolean) {
        compose.waitUntil(45_000) { accountState().let { !it.busy && (it.username != null) == signedIn } }
    }

    private fun signIn(username: String, password: CharArray) {
        compose.onNodeWithTag("account-username").performScrollTo().performTextReplacement(username)
        val setText = compose.onNodeWithTag("account-password").performScrollTo().fetchSemanticsNode()
            .config[SemanticsActions.SetText].action ?: error("Password field unavailable")
        try {
            compose.runOnIdle { check(setText(AnnotatedString(String(password)))) }
            compose.waitForIdle()
            val submit = compose.onAllNodes(hasTestTag("account-submit"))
                .fetchSemanticsNodes(atLeastOneRootRequired = false).single().config[SemanticsActions.OnClick].action
            compose.runOnIdle { check(submit?.invoke() == true) }
        } finally {
            compose.runOnIdle { setText(AnnotatedString("")) }
        }
    }

    @Test
    fun approvedSampleMemberSeesClubWodFeedWithLogo() {
        var stage = "arguments"
        val username = arguments.getString("liveMemberUsername")?.trim().orEmpty()
        val password = arguments.getString("liveMemberPassword").orEmpty().toCharArray()
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val client = OnlineAccounts.client(context)
        var savedId: String? = null
        var draftId: String? = null
        var airplane = false
        try {
            check(username.isNotEmpty() && password.isNotEmpty()) { "Member credentials are required" }

            stage = "status-gated Clubs navigation"
            check(accountState().username == null) { "Start acceptance with the online account signed out" }
            waitFor("nav-clubs")
            compose.onNodeWithTag("nav-clubs").performClick()
            waitFor("clubs-sign-in")

            stage = "native sign-in"
            compose.onNodeWithTag("clubs-sign-in").performScrollTo().performClick()
            waitFor("online-account")
            if (present("account-display-name")) compose.onNodeWithTag("account-mode").performScrollTo().performClick()
            signIn(username, password)
            waitAccount(signedIn = true)
            check(accountState().failure == null)

            stage = "approved membership lookup"
            val memberships = client.request("GET", "/me/memberships")
            check(memberships.status == 200)
            val approvedClubId = Json.parseToJsonElement(memberships.body).jsonObject.getValue("items").jsonArray
                .map { it.jsonObject }
                .firstOrNull { it.getValue("status").jsonPrimitive.content == "APPROVED" }
                ?.getValue("clubId")?.jsonPrimitive?.content ?: error("Sample member has no approved membership")
            val directory = PublicClubTransport(client).get(PublicClubCodec.directoryPath(""))
            check(directory.status == 200)
            val club = PublicClubCodec.page(directory.body).items.firstOrNull { it.id.equals(approvedClubId, true) }
                ?: error("Approved club is not on the first directory page")

            stage = "open approved club"
            compose.onNodeWithTag("account-back").performScrollTo().performClick()
            waitFor("clubs-directory")
            // Club cards are lazy items below today's WOD cards, so scroll to them rather than expecting composition.
            compose.waitUntil(45_000) {
                present("clubs-error") || (!present("clubs-loading") &&
                    runCatching { compose.onNodeWithTag("clubs-directory").performScrollToNode(hasTestTag("club-${club.id}")) }.isSuccess)
            }
            check(!present("clubs-error") && !present("clubs-sign-in"))
            compose.onNodeWithTag("club-${club.id}").performClick()
            waitFor("club-detail-name")
            compose.waitUntil(45_000) { !present("club-detail-loading") }

            stage = "authenticated club logo"
            if (club.hasLogo) {
                compose.waitUntil(45_000) {
                    compose.onAllNodes(hasContentDescription(club.name), useUnmergedTree = true)
                        .fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty()
                }
            }
            check(compose.onAllNodes(hasText("Club logo unavailable", substring = true))
                .fetchSemanticsNodes(atLeastOneRootRequired = false).isEmpty())

            stage = "approved membership"
            compose.onNodeWithTag("club-detail").performScrollToNode(hasTestTag("club-membership"))
            compose.waitUntil(45_000) { !present("club-membership-loading") }
            check(!present("club-membership-error"))
            check(present("club-membership-approved") && !present("club-request-join"))
            check(!present("club-feed-locked"))

            stage = "published WOD feed"
            compose.waitUntil(45_000) {
                runCatching { compose.onNodeWithTag("club-detail").performScrollToNode(tagPrefix("club-wod-")) }.isSuccess ||
                    compose.onAllNodes(hasText("No published WODs", substring = true))
                        .fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty()
            }
            val wods = tagPrefixCount("club-wod-")
            check(wods > 0) { "Approved feed returned no published WODs" }
            check(tagPrefixCount("log-club-wod-") > 0)
            InstrumentationRegistry.getInstrumentation().sendStatus(
                0, Bundle().apply { putString("liveMemberWod", "approved=true; logo=${club.hasLogo}; visibleWods=$wods") },
            )

            stage = "log published club WOD"
            val logTag = compose.onAllNodes(tagPrefix("log-club-wod-")).fetchSemanticsNodes(atLeastOneRootRequired = false)
                .first().config[SemanticsProperties.TestTag]
            val wodId = logTag.removePrefix("log-club-wod-")
            compose.onNodeWithTag("club-detail").performScrollToNode(hasTestTag(logTag))
            // Enabled only once the authenticated logo snapshot is held in memory (or the club has no logo).
            compose.waitUntil(45_000) {
                compose.onAllNodes(hasTestTag(logTag)).fetchSemanticsNodes(atLeastOneRootRequired = false)
                    .any { !it.config.contains(SemanticsProperties.Disabled) }
            }
            compose.onNodeWithTag(logTag).performClick()
            waitFor("log-form")
            var draft: LogDraft? = null
            compose.waitUntil(20_000) {
                compose.runOnIdle { draft = libraryModel().state.value.activeDraft }
                draft != null
            }
            val opened = requireNotNull(draft)
            draftId = opened.workout.id
            val draftProvenance = requireNotNull(opened.clubProvenance) { "Club WOD draft has no provenance" }
            check(draftProvenance == opened.workout.clubProvenance)
            check(draftProvenance.clubId.equals(club.id, true) && draftProvenance.clubName == club.name)
            check(draftProvenance.wodId.equals(wodId, true))
            check(draftProvenance.logoReference == if (club.hasLogo) "/clubs/${club.id}/logo" else null)
            check((draftProvenance.logoSnapshot != null) == club.hasLogo)
            compose.runOnIdle { libraryModel().updateDraft(minimalScores(opened)) }
            compose.onNodeWithTag("log-form").performScrollToNode(hasText("Save result"))
            compose.onNodeWithText("Save result").performClick()
            compose.waitUntil(45_000) {
                var state: dev.trainingplus.feature.workouts.LibraryState? = null
                compose.runOnIdle { state = libraryModel().state.value }
                state!!.lastSavedId != null || (!state!!.saving && state!!.error != null)
            }
            compose.runOnIdle { savedId = libraryModel().state.value.lastSavedId }
            val resultId = savedId ?: error("Club WOD result was not saved")

            stage = "persisted club provenance"
            val stored = requireNotNull(storedResult(resultId)) { "Saved club result is not in the journal" }
            val provenance = requireNotNull(stored.clubProvenance) { "Saved result lost club provenance" }
            check(provenance == draftProvenance) { "Persisted provenance differs from the opened draft" }
            check(stored.workout.clubProvenance == provenance)
            check(provenance.clubId.equals(club.id, true) && provenance.clubName == club.name)
            if (club.hasLogo) {
                val logo = ClubLogoImages.decode(requireNotNull(provenance.logoSnapshot))
                check(logo.width > 0 && logo.height > 0)
                logo.recycle()
            }

            stage = "offline share projection"
            shell("cmd connectivity airplane-mode enable")
            airplane = true
            compose.waitUntil(20_000) { compose.onAllNodes(hasText("Result saved on this device")).fetchSemanticsNodes().isNotEmpty() }
            compose.onAllNodes(hasText(club.name), useUnmergedTree = true).fetchSemanticsNodes(atLeastOneRootRequired = false)
                .let { check(it.isNotEmpty()) { "History result lacks club branding" } }
            if (club.hasLogo) {
                check(compose.onAllNodes(hasContentDescription(club.name), useUnmergedTree = true)
                    .fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty()) { "History result lacks the club logo" }
            }
            check(compose.onAllNodes(hasText("Saved club logo cannot be read.")).fetchSemanticsNodes().isEmpty())
            compose.onNodeWithContentDescription("Share result, ${stored.workout.name}").performScrollTo().performClick()
            waitFor("share-session-$resultId")
            compose.waitUntil(20_000) { present("share-result-preview") || compose.onAllNodes(hasText("Could not open result", substring = true)).fetchSemanticsNodes().isNotEmpty() }
            check(present("share-result-preview")) { "Share Studio could not project the club result offline" }
            val brandPixels = brandSlotDifference(stored, provenance)
            check(brandPixels > 0) { "Rendered card has no club brand" }
            compose.onNodeWithTag("share-close").performClick()
            compose.waitUntil(10_000) { !present("share-result-sheet") }
            shell("cmd connectivity airplane-mode disable")
            airplane = false

            stage = "delete disposable result"
            compose.runOnIdle { libraryModel().deleteResult(resultId) }
            compose.waitUntil(20_000) { storedResult(resultId) == null }
            savedId = null
            InstrumentationRegistry.getInstrumentation().sendStatus(
                0, Bundle().apply {
                    putString(
                        "liveMemberWodLog",
                        "logged=true; provenance=persisted; logoSnapshot=${provenance.logoSnapshot != null}; " +
                            "offlineShare=true; brandPixels=$brandPixels; deleted=true",
                    )
                },
            )

            stage = "native sign-out"
            compose.waitUntil(45_000) { present("nav-clubs") || present("nav-settings") }
            compose.onNodeWithTag("nav-settings").performClick()
            compose.onNodeWithTag("settings-online-account").performScrollTo().performClick()
            waitFor("online-account")
            compose.onNodeWithTag("account-logout").performScrollTo().performClick()
            waitAccount(signedIn = false)
        } catch (error: Throwable) {
            // Only the stage, exception type and closed enums are reported; never credentials or response bodies.
            val account = try { accountState() } catch (_: Throwable) { null }
            val diagnostics = "stage=$stage; error=${error.javaClass.simpleName}; accountFailure=${account?.failure?.name ?: "none"}; " +
                "signedIn=${account?.username != null}; visibleTags=" +
                DIAGNOSTIC_TAGS.filter { tag -> try { present(tag) } catch (_: Throwable) { false } }
            InstrumentationRegistry.getInstrumentation().sendStatus(0, Bundle().apply { putString("liveDiagnostics", diagnostics) })
            throw AssertionError("Live member WOD acceptance failed: $diagnostics")
        } finally {
            password.fill('\u0000')
            if (airplane) runCatching { shell("cmd connectivity airplane-mode disable") }
            // Disposable local artifacts are removed through the app's own deletion paths.
            savedId?.let { id -> runCatching { compose.runOnIdle { libraryModel().deleteResult(id) } } }
            draftId?.let { id ->
                runCatching { compose.runOnIdle { if (libraryModel().state.value.drafts.containsKey(id)) libraryModel().discardDraft(id) } }
            }
            try {
                compose.runOnIdle { if (!accountModel().state.value.busy && accountModel().state.value.username != null) accountModel().logout() }
            } catch (_: Throwable) { /* Best-effort session cleanup without diagnostics. */ }
        }
    }

    private companion object {
        val DIAGNOSTIC_TAGS = listOf(
            "online-account", "account-error", "account-submit", "nav-clubs", "clubs-sign-in", "clubs-directory",
            "clubs-error", "club-detail", "club-membership-error", "club-membership-approved", "club-membership-none",
            "club-membership-pending", "club-feed-locked", "log-form", "share-result-sheet", "share-result-preview",
        )
    }
}