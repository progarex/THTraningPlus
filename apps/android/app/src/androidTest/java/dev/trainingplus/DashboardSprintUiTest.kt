package dev.trainingplus

import android.app.Activity
import android.app.Instrumentation
import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.lifecycle.ViewModelProvider
import androidx.test.platform.app.InstrumentationRegistry
import dev.trainingplus.core.database.BundledLibrary
import dev.trainingplus.core.database.JournalDatabase
import dev.trainingplus.core.database.LocalProfileRow
import dev.trainingplus.core.database.SessionIndex
import dev.trainingplus.core.database.TrainingResultRow
import dev.trainingplus.core.model.BlockResult
import dev.trainingplus.core.model.Division
import dev.trainingplus.core.model.LibraryJson
import dev.trainingplus.core.model.LocalProfile
import dev.trainingplus.core.model.PerformedScore
import dev.trainingplus.core.model.TrainingResult
import dev.trainingplus.feature.workouts.LibraryViewModel
import kotlinx.serialization.encodeToString
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import java.io.File
import java.time.LocalDate
import java.util.concurrent.atomic.AtomicReference

class DashboardSprintUiTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val seed by lazy {
        dev.trainingplus.core.domain.LibraryRules.decode(
            context.assets.open("opentraining_workout_library.json").bufferedReader().use { it.readText() },
        )
    }

    @get:Rule(order = 0)
    val fixture =
        object : ExternalResource() {
            override fun before() {
                if (android.os.Build.VERSION.SDK_INT >= 33) {
                    InstrumentationRegistry.getInstrumentation().uiAutomation.grantRuntimePermission(
                        context.packageName,
                        android.Manifest.permission.POST_NOTIFICATIONS,
                    )
                }
                context.deleteDatabase("journal.db")
                val db = JournalDatabase.open(context)
                try {
                    db.training().saveProfile(LocalProfileRow(payload = """{"name":"Dashboard athlete"}"""))
                    BundledLibrary.importOnce(
                        db,
                    ) { context.assets.open("opentraining_workout_library.json").bufferedReader().use { it.readText() } }
                    val amber = BundledLibrary.read(db).workouts.first { it.id == "amber-circuit" }
                    repeat(2) { index ->
                        val result =
                            TrainingResult(
                                id = "sprint-$index",
                                workout = amber,
                                profile = LocalProfile("Dashboard athlete"),
                                blocks = listOf(BlockResult(PerformedScore.Time(300L - index * 10), Division.RX)),
                                date = LocalDate.now().toString(),
                                savedAt = System.currentTimeMillis() - 10_000 + index * 1000,
                            )
                        db.training().insertResult(TrainingResultRow(result.id, result.savedAt, LibraryJson.encodeToString(result)))
                    }
                    SessionIndex.rebuild(db)
                } finally {
                    db.close()
                }
            }
        }

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<MainActivity>()

    private fun waitFor(text: String) {
        compose.waitUntil(20_000) { compose.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty() }
    }

    @Test
    fun homeTrainingSummaryOpensDedicatedVo2AssessmentAndReturns() {
        compose.waitUntil(20_000) {
            compose.onAllNodesWithTag("home-feed").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag("home-feed").performScrollToNode(hasTestTag("training-vo2-open"))
        compose.onNodeWithTag("training-vo2-open").performClick()
        compose.onNodeWithTag("vo2-screen").assertIsDisplayed()
        compose.onNodeWithTag("vo2-back").performClick()
        compose.onNodeWithTag("nav-home").assertIsSelected()
    }

    private fun shareAndClose(id: String) {
        compose.onAllNodesWithTag("share-action-$id")[0].performClick()
        compose.waitUntil(10_000) {
            compose.onAllNodes(androidx.compose.ui.test.hasTestTag("share-result-sheet")).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag("share-result-sheet").assertExists()
        compose.onNodeWithTag("share-session-$id").assertExists()
        compose.onNodeWithTag("share-close").performClick()
        compose.waitUntil(
            10_000,
        ) { compose.onAllNodes(androidx.compose.ui.test.hasTestTag("share-result-sheet")).fetchSemanticsNodes().isEmpty() }
    }

    @Test
    fun blankCategoryRegressionAndSelectionSurviveRecreation() {
        waitFor("Find workout")
        compose.onNodeWithText("Find workout").performClick()
        waitFor("Search names or movements")
        compose.onNodeWithText("Classics").performScrollTo().performClick()
        waitFor("${seed.workouts.count { it.category == "CLASSIC" }} results · Classics")
        compose.onNodeWithText("Search names or movements").performTextInput("dominada")
        val search = ViewModelProvider(compose.activity)[dev.trainingplus.feature.workouts.SearchViewModel::class.java]
        compose.waitUntil(10_000) { search.state.value.query == "dominada" }
        compose.onNodeWithTag("library-feed").performScrollToNode(hasText("Amber Circuit"))
        compose.onNodeWithTag("library-feed").performScrollToNode(hasText("Search names or movements"))
        compose.onNodeWithText("Search names or movements").performTextReplacement("")
        waitFor("${seed.workouts.count { it.category == "CLASSIC" }} results · Classics")
        compose.activityRule.scenario.recreate()
        waitFor("${seed.workouts.count { it.category == "CLASSIC" }} results · Classics")
        compose.onNodeWithText("Classics").performScrollTo().performClick()
        // Built-in programs add their own session workouts to the library, so count what is stored.
        val db = JournalDatabase.open(InstrumentationRegistry.getInstrumentation().targetContext)
        val stored =
            try {
                db.library().workouts().size + db.tracking().customWorkouts().size
            } finally {
                db.close()
            }
        assertTrue(stored > seed.workouts.size + dev.trainingplus.core.domain.ExpansionLibrary.workouts.size)
        waitFor("$stored results · All")
    }

    @Test
    fun homeHistoryDetailAndDaySheetUseSharedShareAndDeletionClosesIt() {
        waitFor("Find workout")
        compose.onNodeWithTag("home-feed").performScrollToNode(hasText("Last workout"))
        waitFor("Amber Circuit")
        shareAndClose("sprint-1")
        compose.onNodeWithText("Results").performClick()
        waitFor("Results & personal records")
        shareAndClose("sprint-1")
        compose.onAllNodesWithText("Amber Circuit")[0].performClick()
        waitFor("Session detail")
        shareAndClose("sprint-1")
        compose.onNodeWithText("Back").performClick()
        compose.onNodeWithText("Calendar").performClick()
        val description = "${LocalDate.now().format(
            java.time.format.DateTimeFormatter.ofPattern("EEEE d MMMM yyyy", java.util.Locale.getDefault()),
        )}, 2 sessions"
        compose.waitUntil(
            10_000,
        ) { compose.onAllNodes(hasContentDescription(description, substring = true)).fetchSemanticsNodes().isNotEmpty() }
        compose.onAllNodes(hasContentDescription(description, substring = true))[0].performClick()
        compose.waitUntil(
            10_000,
        ) { compose.onAllNodesWithContentDescription("Share result, Amber Circuit").fetchSemanticsNodes().size == 2 }
        shareAndClose("sprint-0")
        compose.onNodeWithTag("share-action-sprint-0").performClick()
        compose.waitUntil(10_000) {
            compose.onAllNodes(androidx.compose.ui.test.hasTestTag("share-result-sheet")).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag("share-session-sprint-0").assertExists()
        val db = JournalDatabase.open(context)
        try {
            db.runInTransaction {
                db.training().deleteResult("sprint-0")
                SessionIndex.rebuild(db)
            }
            assertEquals(1, db.training().results().size)
            compose.waitUntil(10_000) {
                compose.onAllNodes(androidx.compose.ui.test.hasTestTag("share-result-sheet")).fetchSemanticsNodes().isEmpty()
            }
        } finally {
            db.close()
        }
    }

    @Test
    fun deterministicDebugFixtureLoaderIsIdempotent() {
        waitFor("Find workout")
        val vm = ViewModelProvider(compose.activity)[LibraryViewModel::class.java]
        compose.runOnIdle { vm.loadQaFixtures() }
        val db = JournalDatabase.open(context)
        try {
            compose.waitUntil(60_000) { db.training().results().size == 2002 && !vm.state.value.saving }
            compose.runOnIdle { vm.loadQaFixtures() }
            compose.waitUntil(60_000) { !vm.state.value.saving }
            assertEquals(2002, db.training().results().size)
        } finally {
            db.close()
        }
    }

    @Test
    fun snapshotOptionsStayBehindGearAndKeepTheSelectedFormat() {
        waitFor("Find workout")
        compose.onNodeWithTag("home-feed").performScrollToNode(hasText("Last workout"))
        compose.onAllNodesWithTag("share-action-sprint-1")[0].performClick()
        compose.waitUntil(10_000) {
            compose.onAllNodes(androidx.compose.ui.test.hasTestTag("share-result-preview")).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("Create snapshot").assertExists()
        compose.onNodeWithText("Share PNG").assertDoesNotExist()
        compose.onNodeWithTag("studio-options").assertDoesNotExist()
        compose.onNodeWithTag("studio-configure").performClick()
        compose.onNodeWithText("Size").assertExists()
        compose.onNodeWithTag("studio-advanced-panel").assertDoesNotExist()
        compose.onNodeWithTag("studio-zoom").assertDoesNotExist()
        compose.onNodeWithText("1:1").performScrollTo().performClick()
        val photo = context.getString(dev.trainingplus.feature.share.BackgroundKind.PHOTO.label)
        val video = context.getString(dev.trainingplus.feature.share.BackgroundKind.VIDEO.label)
        compose.onNodeWithText(photo).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText(video).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText(photo).performClick()
        compose.onNodeWithTag("studio-select-media").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("studio-zoom").assertDoesNotExist()
        compose.onNodeWithTag("studio-advanced-options").performScrollTo().performClick()
        compose.onNodeWithTag("studio-advanced-panel").assertExists()
        compose.onNodeWithTag("studio-zoom").assertDoesNotExist()
        compose.onNodeWithText("Take photo").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("studio-advanced-options").performScrollTo().performClick()
        compose.onNodeWithTag("studio-advanced-panel").assertDoesNotExist()
        compose.onNodeWithText(context.getString(dev.trainingplus.feature.share.R.string.studio_solid)).performScrollTo().performClick()
        compose.onNodeWithTag("studio-configure-done").performScrollTo().performClick()
        compose.onNodeWithTag("studio-options").assertDoesNotExist()
        compose.onNodeWithTag("share-result-preview").performScrollTo()
        val frame = compose.onAllNodesWithTag("studio-card-frame")[0].fetchSemanticsNode().boundsInRoot
        assertEquals(1.0, (frame.width / frame.height).toDouble(), 0.01)
        compose.onNodeWithTag("studio-configure").performScrollTo().performClick()
        compose.onNodeWithText("1:1").assertIsSelected()
    }

    @Test
    fun exportUsesReadablePngAndNativeChooserWithTemporaryReadGrant() {
        waitFor("Find workout")
        compose.onNodeWithTag("home-feed").performScrollToNode(hasText("Last workout"))
        compose.onAllNodesWithContentDescription("Share result, Amber Circuit")[0].performClick()
        compose.waitUntil(10_000) {
            compose.onAllNodes(androidx.compose.ui.test.hasTestTag("share-result-preview")).fetchSemanticsNodes().isNotEmpty()
        }
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val frame = compose.onAllNodesWithTag("studio-card-frame")[0].fetchSemanticsNode().boundsInRoot
        assertEquals(9.0 / 16.0, (frame.width / frame.height).toDouble(), 0.01)
        val chooser = AtomicReference<Intent>()
        val monitor =
            object : Instrumentation.ActivityMonitor() {
                override fun onStartActivity(intent: Intent): Instrumentation.ActivityResult? {
                    if (intent.action != Intent.ACTION_CHOOSER) return null
                    chooser.set(intent)
                    return Instrumentation.ActivityResult(Activity.RESULT_CANCELED, null)
                }
            }
        instrumentation.addMonitor(monitor)
        try {
            compose.onNodeWithTag("share-export").performScrollTo().performClick()
            compose.waitUntil(30_000) {
                compose.onAllNodes(androidx.compose.ui.test.hasTestTag("studio-open-chooser")).fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNodeWithTag("studio-open-chooser").performScrollTo().performClick()
            compose.waitUntil(10_000) { chooser.get() != null }
            @Suppress("DEPRECATION")
            val send = requireNotNull(chooser.get().getParcelableExtra<Intent>(Intent.EXTRA_INTENT))
            assertEquals(Intent.ACTION_SEND, send.action)
            assertEquals("image/png", send.type)
            assertTrue(send.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0)
            @Suppress("DEPRECATION")
            val uri = requireNotNull(send.getParcelableExtra<Uri>(Intent.EXTRA_STREAM))
            assertEquals("content", uri.scheme)
            assertEquals("dev.trainingplus.journal.share.studio", uri.authority)
            assertEquals(uri, send.clipData?.getItemAt(0)?.uri)
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri).use { BitmapFactory.decodeStream(requireNotNull(it), null, bounds) }
            assertTrue(bounds.outWidth > 0 && bounds.outHeight > 0)
        } finally {
            instrumentation.removeMonitor(monitor)
        }
    }

    @Test
    fun captureDashboardCalendarAndDaySheetInBothLanguagesAndThemes() {
        waitFor("Find workout")
        val vm = ViewModelProvider(compose.activity)[LibraryViewModel::class.java]
        val output = InstrumentationRegistry.getArguments().getString("additionalTestOutputDir")
        val folder = File(output?.let(::File) ?: requireNotNull(context.getExternalFilesDir(null)), "qa-screenshots")
        check(folder.isDirectory || folder.mkdirs()) { "Cannot create screenshot output: $folder" }

        fun capture(name: String) {
            compose.waitForIdle()
            val instrumentation = InstrumentationRegistry.getInstrumentation()
            instrumentation.waitForIdleSync()
            compose.waitUntil(10_000) {
                val command = instrumentation.uiAutomation.executeShellCommand("dumpsys window")
                val focus =
                    android.os.ParcelFileDescriptor.AutoCloseInputStream(command).bufferedReader().use { reader ->
                        reader.lineSequence().firstOrNull { it.contains("mCurrentFocus=") }
                    }
                focus?.contains("${context.packageName}/") == true
            }
            android.os.SystemClock.sleep(400)
            File(folder, "$name.png").outputStream().use {
                check(instrumentation.uiAutomation.takeScreenshot().compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it))
            }
        }
        for (language in listOf("en", "es")) for (theme in listOf("light", "dark")) {
            compose.runOnIdle {
                vm.updatePreference("locale", language)
                vm.updatePreference("theme", theme)
            }
            compose.waitUntil(10_000) { vm.state.value.preferences.locale == language && vm.state.value.preferences.theme == theme }
            val spanish = language == "es"
            compose.onNodeWithText(if (spanish) "Inicio" else "Home").performClick()
            compose.onNodeWithTag("home-feed").performScrollToNode(hasText(if (spanish) "\u00daltimo entrenamiento" else "Last workout"))
            capture("last-$language-$theme")
            compose.onAllNodesWithTag("share-action-sprint-1")[0].performClick()
            compose.waitUntil(10_000) {
                compose.onAllNodes(androidx.compose.ui.test.hasTestTag("share-result-preview")).fetchSemanticsNodes().isNotEmpty()
            }
            capture("studio-$language-$theme")
            compose.onNodeWithTag("studio-configure").performClick()
            compose.onNodeWithTag("studio-configure-done").performScrollTo()
            capture("studio-options-$language-$theme")
            compose.onNodeWithTag("share-close").performScrollTo().performClick()
            compose.waitUntil(10_000) {
                compose.onAllNodes(androidx.compose.ui.test.hasTestTag("share-result-sheet")).fetchSemanticsNodes().isEmpty()
            }
            compose.onNodeWithTag("home-feed").performScrollToNode(hasText(if (spanish) "Tu entrenamiento" else "Your training"))
            capture("stats-$language-$theme")
            compose.onNodeWithText(if (spanish) "Resultados" else "Results").performClick()
            compose.onNodeWithText(if (spanish) "Calendario" else "Calendar").performClick()
            val locale = if (spanish) java.util.Locale.forLanguageTag("es-ES") else java.util.Locale.forLanguageTag("en-US")
            val description = "${LocalDate.now().format(
                java.time.format.DateTimeFormatter.ofPattern("EEEE d MMMM yyyy", locale),
            )}, 2 ${if (spanish) "sesiones" else "sessions"}"
            compose.waitUntil(
                10_000,
            ) { compose.onAllNodes(hasContentDescription(description, substring = true)).fetchSemanticsNodes().isNotEmpty() }
            capture("calendar-$language-$theme")
            compose.onAllNodes(hasContentDescription(description, substring = true))[0].performClick()
            compose.waitUntil(10_000) {
                val label = if (spanish) "Compartir resultado, Amber Circuit" else "Share result, Amber Circuit"
                compose.onAllNodesWithContentDescription(label).fetchSemanticsNodes().size == 2
            }
            compose.onNodeWithTag("day-close").assertIsDisplayed()
            capture("day-$language-$theme")
            compose.onNodeWithTag("day-close").performClick()
        }
    }
}
