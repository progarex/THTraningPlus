package dev.trainingplus.feature.gps

import android.app.Application
import android.content.res.Configuration
import android.content.res.Resources
import android.util.Log
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import dev.trainingplus.core.database.AppSettingsRow
import dev.trainingplus.core.database.JournalDatabase
import dev.trainingplus.core.database.LiveTrackRow
import dev.trainingplus.core.database.SessionIndex
import dev.trainingplus.core.database.TrackPointRow
import dev.trainingplus.feature.share.RoutePoint
import dev.trainingplus.feature.share.loadPrivateRoute
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.util.Locale

data class ActivitySummaryData(
    val track: LiveTrackRow?,
    val points: List<TrackPointRow> = emptyList(),
    val privateRoute: List<List<RoutePoint>> = emptyList(),
    val loaded: Boolean = false,
)

class TrackingViewModel(application: Application, private val saved: SavedStateHandle) : AndroidViewModel(application) {
    private val database = JournalDatabase.open(application)
    val error = MutableStateFlow<String?>(null)
    val loaded = MutableStateFlow(false)
    val tracks =
        database.tracking().observe()
            .onEach { loaded.value = true }
            .catch { report(it) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val summaryId = saved.getStateFlow<String?>("activity-summary", null)
    val finishRequest = saved.getStateFlow<String?>("activity-finish-request", null)
    val pendingFinish = saved.getStateFlow<String?>("activity-pending-finish", null)
    val undoId = saved.getStateFlow<String?>("activity-undo", null)
    val navigation = saved.getStateFlow("activity-navigation", 0L)
    val settings =
        database.invalidationTracker.createFlow("app_settings")
            .map { JSONObject(database.settings().read() ?: "{}") }
            .flowOn(Dispatchers.IO)
            .catch { report(it) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), JSONObject())
    val saving = MutableStateFlow(false)

    fun report(failure: Throwable) {
        if (failure is CancellationException) throw failure
        Log.e("GpsActivity", "GPS action failed", failure)
        error.value = failure.message ?: failure.javaClass.simpleName
    }

    fun clearError() {
        error.value = null
    }

    fun summary(id: String?) {
        saved["activity-summary"] = id
    }

    fun requestFinish(id: String) {
        saved["activity-finish-request"] = id
        openTracking()
    }

    fun openTracking() {
        saved["activity-summary"] = null
        saved["activity-navigation"] = navigation.value + 1
    }

    fun consumeNavigation() {
        saved["activity-navigation"] = 0L
    }

    fun consumeFinishRequest() {
        saved["activity-finish-request"] = null
    }

    fun finishPending(id: String?) {
        saved["activity-pending-finish"] = id
    }

    fun undo(id: String?) {
        saved["activity-undo"] = id
    }

    fun observeSummary(id: String) =
        database.invalidationTracker.createFlow("live_tracks", "track_points", "app_settings")
            .map {
                val track = database.tracking().track(id)
                ActivitySummaryData(
                    track,
                    if (track == null) emptyList() else database.tracking().points(id),
                    if (track == null) emptyList() else loadPrivateRoute(getApplication(), id),
                    loaded = true,
                )
            }.flowOn(Dispatchers.IO).catch { report(it) }

    fun autoPause(
        sport: String,
        enabled: Boolean,
    ) = updateSettings { json ->
        val sports = json.optJSONObject("gpsAutoPauseBySport") ?: JSONObject()
        sports.put(sport, enabled)
        json.put("gpsAutoPauseBySport", sports)
    }

    fun batteryTipSeen() = updateSettings { it.put("gpsBatteryTipSeen", true) }

    fun speedUnit(mph: Boolean) = updateSettings { it.put("gpsSpeedUnit", if (mph) "mph" else "kmh") }

    private fun updateSettings(change: (JSONObject) -> Unit) {
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    database.runInTransaction {
                        val latest = JSONObject(database.settings().read() ?: "{}")
                        change(latest)
                        database.settings().write(AppSettingsRow(payload = latest.toString()))
                    }
                }
            } catch (failure: Exception) {
                report(failure)
            }
        }
    }

    fun edit(
        id: String,
        title: String,
        notes: String,
        sport: String,
        onSaved: () -> Unit,
    ) {
        require(title.trim().length in 1..100 && notes.length <= 4000)
        require(sport in setOf("free-run", "hike", "bike", "walk", "trail-run"))
        saving.value = true
        clearError()
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    database.runInTransaction {
                        val current = requireNotNull(database.tracking().track(id)) { "Activity no longer exists" }
                        check(current.status == "FINISHED") { "Finish the activity before editing it" }
                        database.tracking().write(current.copy(title = title.trim(), notes = notes, sport = sport))
                        if (current.resultId != null) SessionIndex.rebuild(database)
                    }
                }
                onSaved()
            } catch (failure: Exception) {
                report(failure)
            } finally {
                saving.value = false
            }
        }
    }

    override fun onCleared() {
        database.close()
    }
}

@Composable
internal fun gpsResources(spanish: Boolean): Resources {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    return remember(context, configuration, spanish) {
        context.createConfigurationContext(
            Configuration(configuration).apply {
                setLocale(
                    if (configuration.locales[0].language in setOf("ca", "it")) {
                        configuration.locales[0]
                    } else {
                        Locale.forLanguageTag(if (spanish) "es-ES" else "en-GB")
                    },
                )
            },
        ).resources
    }
}
