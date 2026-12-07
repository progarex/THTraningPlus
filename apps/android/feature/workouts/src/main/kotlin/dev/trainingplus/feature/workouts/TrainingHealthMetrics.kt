package dev.trainingplus.feature.workouts

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.trainingplus.core.designsystem.LocalOpenTrainingAppearance
import dev.trainingplus.core.designsystem.homeDesignColors
import dev.trainingplus.feature.health.HealthConnectState
import dev.trainingplus.feature.health.Vo2AssessmentResult
import dev.trainingplus.feature.health.Vo2AssessmentStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.NumberFormat
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

private data class Vo2DashboardValue(
    val snapshot: HealthConnectState? = null,
    val result: Vo2AssessmentResult? = null,
    val failed: Boolean = false,
)

@Composable
internal fun TrainingHealthSummary(
    health: HealthConnectState,
    localeTag: String,
    onVo2Assessment: () -> Unit,
) {
    val context = LocalContext.current.applicationContext
    val store = remember(context) { Vo2AssessmentStore(context) }
    val prediction by produceState(Vo2DashboardValue(), health) {
        value = Vo2DashboardValue()
        try {
            value = Vo2DashboardValue(health, withContext(Dispatchers.IO) { store.latestEligible(health) })
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            value = Vo2DashboardValue(health, failed = true)
        }
    }
    val current = prediction.takeIf { it.snapshot == health }
    val result = current?.result
    val date =
        result?.let {
            DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)
                .withLocale(Locale.forLanguageTag(localeTag))
                .withZone(ZoneId.systemDefault())
                .format(Instant.ofEpochMilli(it.startMillis))
        }
    Column {
        TrainingHealthMetrics(health, localeTag, onVo2Assessment, result?.predictedVo2Max, date)
        if (current?.failed == true) {
            Text(
                stringResource(R.string.dashboard_vo2_error),
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.labelSmall,
            )
        }
    }
}

@Composable
fun TrainingHealthMetrics(
    health: HealthConnectState,
    localeTag: String,
    onVo2Assessment: () -> Unit,
    predictedVo2: Double? = null,
    predictionDate: String? = null,
) {
    val number = remember(localeTag) { NumberFormat.getIntegerInstance(Locale.forLanguageTag(localeTag)) }
    val summary = health.summary
    val steps = health.connected && "android.permission.health.READ_STEPS" in health.grantedPermissions
    val heartRate =
        health.connected &&
            "android.permission.health.READ_EXERCISE" in health.grantedPermissions &&
            "android.permission.health.READ_HEART_RATE" in health.grantedPermissions
    val predictionAllowed =
        health.connected &&
            "android.permission.health.READ_EXERCISE" in health.grantedPermissions &&
            "android.permission.health.READ_DISTANCE" in health.grantedPermissions
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (steps || heartRate) {
            BoxWithConstraints(Modifier.fillMaxWidth().testTag("training-health-metrics")) {
                val singleColumn =
                    maxWidth < 280.dp ||
                        LocalDensity.current.fontScale * LocalOpenTrainingAppearance.current.textScale.factor >= 1.5f
                val cells: List<@Composable (Modifier) -> Unit> =
                    buildList {
                        if (steps) {
                            add { modifier ->
                                TrainingHealthMetricCell(
                                    stringResource(R.string.dashboard_steps_today),
                                    summary?.todaySteps?.let(number::format) ?: "—",
                                    summary?.periodSteps?.let {
                                        stringResource(R.string.dashboard_steps_period, number.format(it), summary.periodDays)
                                    } ?: stringResource(R.string.dashboard_health_no_data),
                                    modifier.testTag("training-steps"),
                                )
                            }
                        }
                        if (heartRate) {
                            add { modifier ->
                                TrainingHealthMetricCell(
                                    stringResource(R.string.dashboard_workout_hr),
                                    summary?.workoutAverageHeartRate?.let {
                                        stringResource(R.string.dashboard_heart_rate_value, number.format(it))
                                    } ?: "—",
                                    summary?.let { stringResource(R.string.dashboard_workout_hr_period, it.periodDays) }
                                        ?: stringResource(R.string.dashboard_health_no_data),
                                    modifier.testTag("training-workout-hr"),
                                )
                            }
                        }
                    }
                if (singleColumn) {
                    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        cells.forEach { it(Modifier.fillMaxWidth()) }
                    }
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        cells.forEach { it(Modifier.weight(1f)) }
                    }
                }
            }
            if (health.summaryRefreshing) {
                Text(stringResource(R.string.dashboard_health_refreshing), style = MaterialTheme.typography.labelSmall)
            }
            if (summary?.partialCoverage == true) {
                Text(
                    stringResource(R.string.dashboard_health_partial),
                    color = homeDesignColors.ink2,
                    style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.testTag("training-health-partial"),
                )
            }
            if (summary?.error != null) {
                Text(
                    stringResource(R.string.dashboard_health_error),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.testTag("training-health-error"),
                )
            }
        }
        if (predictionAllowed && predictedVo2 != null) {
            Column(
                Modifier.semantics(mergeDescendants = true) {}.testTag("training-vo2"),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    stringResource(R.string.dashboard_vo2_prediction),
                    color = homeDesignColors.ink2,
                    style = MaterialTheme.typography.labelMedium,
                )
                Text(
                    stringResource(
                        R.string.dashboard_vo2_value,
                        String.format(Locale.forLanguageTag(localeTag), "%.1f", predictedVo2),
                    ),
                    style = MaterialTheme.typography.displayMedium,
                )
                Text(
                    stringResource(R.string.dashboard_vo2_date, predictionDate.orEmpty()),
                    color = homeDesignColors.ink2,
                    style = MaterialTheme.typography.labelSmall,
                )
            }
        }
        TextButton(onClick = onVo2Assessment, modifier = Modifier.testTag("training-vo2-open")) {
            Text(stringResource(R.string.dashboard_vo2_open))
        }
    }
}

@Composable
private fun TrainingHealthMetricCell(
    label: String,
    value: String,
    detail: String,
    modifier: Modifier,
) {
    Column(modifier.semantics(mergeDescendants = true) {}, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(label, color = homeDesignColors.ink2, style = MaterialTheme.typography.labelMedium)
        Text(value, style = MaterialTheme.typography.displayMedium)
        Text(detail, color = homeDesignColors.ink2, style = MaterialTheme.typography.labelSmall)
    }
}
