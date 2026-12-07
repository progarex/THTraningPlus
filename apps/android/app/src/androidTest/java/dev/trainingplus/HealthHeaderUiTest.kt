package dev.trainingplus

import android.app.Application
import android.content.res.Configuration
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertContentDescriptionContains
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.test.core.app.ApplicationProvider
import dev.trainingplus.feature.health.HealthConnectHeaderAction
import dev.trainingplus.feature.health.HealthConnectScreen
import dev.trainingplus.feature.health.HealthConnectState
import dev.trainingplus.feature.health.HealthConnectViewModel
import dev.trainingplus.feature.health.HealthDashboardSummary
import dev.trainingplus.feature.health.Vo2AssessmentScreen
import dev.trainingplus.feature.health.HealthActivityList
import dev.trainingplus.core.database.HealthActivityRow
import dev.trainingplus.core.model.HealthConnectSource
import dev.trainingplus.feature.health.HealthJournalMetrics
import dev.trainingplus.feature.workouts.TrainingHealthMetrics
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import java.util.Locale

class HealthHeaderUiTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun trainingSummaryShowsStepsAndHeartRateAndKeepsPermissionGatedVo2Prediction() {
        val health =
            mutableStateOf(
                HealthConnectState(
                    connected = true,
                    grantedPermissions =
                        setOf(
                            "android.permission.health.READ_EXERCISE",
                            "android.permission.health.READ_DISTANCE",
                            "android.permission.health.READ_STEPS",
                            "android.permission.health.READ_HEART_RATE",
                        ),
                    summary = HealthDashboardSummary(7, 7200, 13600, 142.0),
                ),
            )
        var opens = 0
        compose.setContent {
            MaterialTheme {
                TrainingHealthMetrics(health.value, "en", { opens++ }, predictedVo2 = 44.6, predictionDate = "2026-12-02")
            }
        }
        compose.onNodeWithText("Steps today").assertIsDisplayed()
        compose.onNodeWithText("Workout avg HR").assertIsDisplayed()
        compose.onNodeWithText("13,600 steps in 7 days").assertIsDisplayed()
        compose.onNodeWithText("142 bpm").assertIsDisplayed()
        compose.onNodeWithTag("training-vo2").assertIsDisplayed()
        compose.runOnIdle {
            health.value = health.value.copy(summary = HealthDashboardSummary(90, 7200, 19100, 138.0))
        }
        compose.onNodeWithText("19,100 steps in 90 days").assertIsDisplayed()
        compose.onNodeWithText("138 bpm").assertIsDisplayed()
        compose.runOnIdle {
            health.value = health.value.copy(
                grantedPermissions = setOf("android.permission.health.READ_EXERCISE", "android.permission.health.READ_HEART_RATE"),
            )
        }
        compose.onNodeWithTag("training-vo2").assertDoesNotExist()
        compose.onNodeWithTag("training-steps").assertDoesNotExist()
        compose.onNodeWithTag("training-workout-hr").assertIsDisplayed()
        compose.runOnIdle { health.value = health.value.copy(connected = false) }
        compose.onNodeWithTag("training-workout-hr").assertDoesNotExist()
        compose.onNodeWithTag("training-vo2-open").performClick()
        compose.runOnIdle { assertEquals(1, opens) }
    }

    @Test
    fun installedManifestAndPermissionRequestIncludeFiveUserFacingTypes() {
        val application = ApplicationProvider.getApplicationContext<Application>()
        val owner = object : ViewModelStoreOwner {
            override val viewModelStore = ViewModelStore()
        }
        val model = ViewModelProvider(owner, ViewModelProvider.AndroidViewModelFactory(application))[HealthConnectViewModel::class.java]
        try {
            val expected =
                setOf(
                    "android.permission.health.READ_EXERCISE",
                    "android.permission.health.READ_DISTANCE",
                    "android.permission.health.READ_ACTIVE_CALORIES_BURNED",
                    "android.permission.health.READ_HEART_RATE",
                    "android.permission.health.READ_STEPS",
                )
            assertEquals(expected, model.requestPermissions())
            val installed = application.packageManager.getPackageInfo(
                application.packageName,
                android.content.pm.PackageManager.GET_PERMISSIONS,
            ).requestedPermissions.orEmpty().filter { it.startsWith("android.permission.health.") }.toSet()
            assertEquals(expected, installed)
        } finally {
            owner.viewModelStore.clear()
        }
    }

    @Test
    fun vo2AssessmentExplainsAccessAndCannotSaveWithoutAValidSource() {
        var opens = 0
        compose.setContent {
            MaterialTheme {
                Vo2AssessmentScreen(HealthConnectState(), "en", {}, { opens++ }, {})
            }
        }
        compose.onNodeWithTag("vo2-screen").assertIsDisplayed()
        compose.onNodeWithTag("vo2-content").performScrollToNode(hasTestTag("vo2-connect"))
        compose.onNodeWithTag("vo2-connect").performClick()
        compose.runOnIdle { assertEquals(1, opens) }
        compose.onNodeWithTag("vo2-content").performScrollToNode(hasTestTag("vo2-assessment-save"))
        compose.onNodeWithTag("vo2-assessment-save").assertIsNotEnabled()
    }

    @Test
    fun disconnectedHeaderOpensConsentInsteadOfReading() {
        var refreshes = 0
        var opens = 0
        compose.setContent {
            MaterialTheme {
                HealthConnectHeaderAction(
                    HealthConnectState(available = true),
                    "en",
                    { refreshes++ },
                    { opens++ },
                    Modifier.testTag("health"),
                )
            }
        }
        compose.onNodeWithTag("health").performClick()
        compose.runOnIdle {
            assertEquals(0, refreshes)
            assertEquals(1, opens)
        }
    }

    @Test
    fun connectedHeaderRefreshesInTheSelectedLanguage() {
        var refreshes = 0
        var opens = 0
        compose.setContent {
            MaterialTheme {
                HealthConnectHeaderAction(
                    HealthConnectState(available = true, connected = true),
                    "ca",
                    { refreshes++ },
                    { opens++ },
                    Modifier.testTag("health"),
                )
            }
        }
        compose.onNodeWithTag("health").assertContentDescriptionContains("Actualitza", substring = true).performClick()
        compose.runOnIdle {
            assertEquals(1, refreshes)
            assertEquals(0, opens)
        }
    }

    @Test
    fun loadingHeaderIsDisabledAndAnnouncedInItalian() {
        compose.setContent {
            MaterialTheme {
                HealthConnectHeaderAction(
                    HealthConnectState(available = true, connected = true, refreshing = true),
                    "it",
                    {},
                    {},
                    Modifier.testTag("health"),
                )
            }
        }
        compose.onNodeWithTag("health").assertIsNotEnabled()
        compose.onNodeWithTag("health").assertContentDescriptionContains("Aggiornamento", substring = true)
    }

    @Test
    fun failedRefreshOpensAnActionableStatusScreen() {
        var opens = 0
        compose.setContent {
            MaterialTheme {
                HealthConnectHeaderAction(
                    HealthConnectState(available = true, connected = true, error = "refresh"),
                    "es",
                    {},
                    { opens++ },
                    Modifier.testTag("health"),
                )
            }
        }
        compose.onNodeWithTag("health").performClick()
        compose.runOnIdle { assertEquals(1, opens) }
    }

    @Test
    fun localizedSetupRetainsThePermissionLauncherOwner() {
        val application = ApplicationProvider.getApplicationContext<Application>()
        val owner = object : ViewModelStoreOwner {
            override val viewModelStore = ViewModelStore()
        }
        val viewModel = ViewModelProvider(
            owner,
            ViewModelProvider.AndroidViewModelFactory(application),
        )[HealthConnectViewModel::class.java]
        val language = mutableStateOf("ca")
        try {
            compose.setContent {
                MaterialTheme {
                    HealthConnectScreen(viewModel, language.value, onBack = {})
                }

            }
            for (tag in listOf("ca", "it")) {
                compose.runOnIdle { language.value = tag }
                val resources = application.createConfigurationContext(
                    Configuration(application.resources.configuration).apply { setLocale(Locale.forLanguageTag(tag)) },
                ).resources
                compose.onNodeWithText(
                    resources.getString(dev.trainingplus.feature.health.R.string.health_connect),
                ).assertIsDisplayed()
            }
        } finally {
            compose.runOnIdle { owner.viewModelStore.clear() }
        }
    }

    @Test
    fun journalShowsHeartRateStepsSourceAndEnergy() {
        compose.setContent {
            MaterialTheme {
                HealthJournalMetrics(
                    HealthConnectSource("yoga", "garmin", "Garmin", 83, 120, 160, 200.0, 1000),
                    "en",
                )
            }
        }
        compose.onNodeWithTag("health-journal-metrics").assertIsDisplayed()
        compose.onNodeWithText("Source: Garmin").assertIsDisplayed()
        compose.onNodeWithText("Average heart rate: 120 bpm").assertIsDisplayed()
        compose.onNodeWithText("Maximum heart rate: 160 bpm").assertIsDisplayed()
        compose.onNodeWithText("Active energy: 200 kcal").assertIsDisplayed()
        compose.onNodeWithText("Steps: 1,000").assertIsDisplayed()
    }

    @Test
    fun missingProviderMetricsStayAbsentAndReportedZeroEnergyIsPreserved() {
        val source = mutableStateOf<HealthConnectSource?>(null)
        compose.setContent {
            MaterialTheme { HealthJournalMetrics(source.value, "en") }
        }
        compose.onNodeWithTag("health-journal-metrics").assertDoesNotExist()
        compose.runOnIdle { source.value = HealthConnectSource("yoga", "garmin", "Garmin", 83, activeKilocalories = 0.0, steps = 0) }
        compose.onNodeWithText("Steps: 0").assertIsDisplayed()
        compose.onNodeWithText("Average heart rate:", substring = true).assertDoesNotExist()
        compose.onNodeWithText("Maximum heart rate:", substring = true).assertDoesNotExist()
        compose.onNodeWithText("Active energy: 0 kcal").assertIsDisplayed()
    }

    @Test
    fun importedGarminSourceShowsAShortLabelNotItsPackageName() {
        compose.setContent {
            MaterialTheme {
                HealthActivityList(
                    listOf(
                        HealthActivityRow(
                            "test", "com.garmin.android.apps.connectmobile", null, "Morning run", 56,
                            1_000_000, 2_800_000, 5000.0, 140, 170, 300.0, 6000,
                        ),
                    ),
                    "en",
                    {},
                )
            }
        }
        compose.onNodeWithText("Source: Garmin").assertIsDisplayed()
    }
}
