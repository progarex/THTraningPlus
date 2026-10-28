package dev.trainingplus.feature.health

import android.app.Application
import androidx.health.connect.client.records.ActiveCaloriesBurnedRecord
import androidx.health.connect.client.records.DistanceRecord
import androidx.health.connect.client.records.ExerciseSessionRecord
import androidx.health.connect.client.records.HeartRateRecord
import androidx.health.connect.client.records.StepsRecord
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import dev.trainingplus.core.database.HealthActivityRow
import dev.trainingplus.core.database.HealthJournal
import dev.trainingplus.core.database.HealthProfileRequiredException
import dev.trainingplus.core.database.HealthSyncRow
import dev.trainingplus.core.database.JournalDatabase
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withLock
import kotlin.coroutines.coroutineContext

data class HealthConnectState(
    val available: Boolean = false,
    val connected: Boolean = false,
    val refreshing: Boolean = false,
    /** A localized resource key, never provider exception text containing health data. */
    val error: String? = null,
    val lastRefreshEpochMillis: Long? = null,
    val grantedPermissions: Set<String> = emptySet(),
    val activities: List<HealthActivityRow> = emptyList(),
)

class HealthConnectViewModel(application: Application) : AndroidViewModel(application) {
    private val database = JournalDatabase.open(application)
    private val dao = database.health()
    private val reader = HealthConnectReader(application)
    private val mutableState = MutableStateFlow(HealthConnectState(available = reader.available()))
    val state: StateFlow<HealthConnectState> = mutableState.asStateFlow()
    val permissions: Set<String> get() = HealthConnectReader.permissions
    private val mutex = HealthConnectManager.gate
    private var importJob: Job? = null

    @Volatile private var foreground = false

    @Volatile private var stopped = false
    private var permissionGeneration = HealthConnectManager.generation.get()

    init {
        viewModelScope.launch(Dispatchers.IO) {
            dao.observeActivities().collect { rows ->
                mutableState.update { it.copy(activities = HealthImportPolicy.preferredActivities(rows)) }
            }
        }
        viewModelScope.launch(Dispatchers.IO) {
            dao.observeSync().collect { saved ->
                mutableState.update {
                    it.copy(
                        connected = saved?.enabled == true && !HealthConnectManager.stopped,
                        lastRefreshEpochMillis = saved?.lastRefreshMillis,
                    )
                }
            }
        }
    }

    fun onForeground() {
        foreground = true
        mutableState.update { it.copy(available = reader.available()) }
        refresh()
    }

    fun onBackground() {
        foreground = false
        importJob?.cancel()
        mutableState.update { it.copy(refreshing = false) }
    }

    fun requestPermissions(): Set<String> {
        permissionGeneration = HealthConnectManager.generation.get()
        return permissions
    }

    fun onPermissionsResult(granted: Set<String>) {
        val requestedAt = permissionGeneration
        val readPermissions = granted.intersect(permissions)
        viewModelScope.launch(Dispatchers.IO) {
            mutex.withLock {
                if (requestedAt != HealthConnectManager.generation.get()) return@withLock
                stopped = false
                HealthConnectManager.stopped = false
                val connected = HealthConnectReader.permission(ExerciseSessionRecord::class) in readPermissions
                val previous = dao.sync() ?: HealthSyncRow()
                if (connected) {
                    clearRevokedMetrics(readPermissions)
                    dao.saveSync(
                        previous.copy(
                            enabled = true,
                            readFromMillis = previous.readFromMillis ?: (System.currentTimeMillis() - 30L * 24 * 60 * 60 * 1000),
                        ),
                    )
                } else {
                    clearImportedResults()
                }
                mutableState.update {
                    it.copy(
                        connected = connected,
                        grantedPermissions = readPermissions,
                        error = if (connected) null else "permissions",
                    )
                }
            }
            refresh()
        }
    }

    fun refresh() {
        if (!foreground || stopped || HealthConnectManager.stopped || importJob?.isActive == true) return
        importJob =
            viewModelScope.launch(Dispatchers.IO) {
                val job = coroutineContext[Job]!!
                HealthConnectManager.imports += job
                job.invokeOnCompletion { HealthConnectManager.imports -= job }
                mutex.withLock {
                    val previous = dao.sync() ?: return@withLock
                    if (!previous.enabled || stopped || HealthConnectManager.stopped || !foreground) return@withLock
                    val available = reader.available()
                    mutableState.update {
                        it.copy(available = available, refreshing = available, error = if (available) null else "unavailable")
                    }
                    if (!available) return@withLock
                    try {
                        val client = reader.client()
                        val granted = client.permissionController.getGrantedPermissions().intersect(permissions)
                        mutableState.update { it.copy(grantedPermissions = granted) }
                        if (HealthConnectReader.permission(ExerciseSessionRecord::class) !in granted) {
                            // Revoked exercise access: erase cached health data but keep deletion suppressions.
                            clearImportedResults()
                            mutableState.update { it.copy(connected = false, error = "permissions") }
                            return@withLock
                        }
                        // Clear metrics immediately when their permission is revoked, even if a subsequent provider read fails.
                        if (previous.permissions != granted.sorted().joinToString(",")) {
                            clearRevokedMetrics(granted)
                        }
                        val batch = reader.read(client, granted, previous, dao.activities())
                        coroutineContext.ensureActive()
                        if (!stopped && !HealthConnectManager.stopped && foreground) {
                            val cached = dao.activities()
                            val links = cached.associate { it.id to it.manualResultId }
                            val current = if (batch.replace) emptyList() else cached
                            val merged =
                                (
                                    current.filterNot { it.id in batch.deleted || batch.rows.any { next -> next.id == it.id } } +
                                        batch.rows.map { it.copy(manualResultId = links[it.id]?.takeIf(dao::manualResultExists)) }
                                )
                                    .filterNot { dao.suppressed(it.id) }
                            val mapped = HealthJournalMapping.canonicalActivities(getApplication(), merged)
                            database.runInTransaction {
                                dao.applySync(batch.rows, batch.deleted, batch.replace, batch.state)
                                reconcile(mapped)
                            }
                            mutableState.update {
                                it.copy(connected = true, lastRefreshEpochMillis = batch.state.lastRefreshMillis, error = null)
                            }
                        }
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: HealthProfileRequiredException) {
                        mutableState.update { it.copy(error = "profile") }
                    } catch (_: SecurityException) {
                        clearImportedResults()
                        mutableState.update { it.copy(connected = false, grantedPermissions = emptySet(), error = "permissions") }
                    } catch (_: Exception) {
                        mutableState.update { it.copy(error = "refresh") }
                    } finally {
                        mutableState.update { it.copy(refreshing = false) }
                    }
                }
            }
    }

    /** Stops import synchronously; returned job completes local deletion. No Health Connect data is written. */
    fun disconnect(deleteData: Boolean): Job {
        stopped = true
        HealthConnectManager.stopped = true
        HealthConnectManager.generation.incrementAndGet()
        importJob?.cancel()
        mutableState.update { it.copy(connected = false, refreshing = false, lastRefreshEpochMillis = null, error = null) }
        return viewModelScope.launch(Dispatchers.IO) {
            mutex.withLock {
                database.runInTransaction {
                    if (deleteData) HealthJournal.clear(database)
                    dao.disconnect(deleteData)
                }
            }
        }
    }

    fun reset(): Job = disconnect(deleteData = true)

    private fun clearRevokedMetrics(granted: Set<String>) {
        database.runInTransaction {
            dao.clearRevokedMetrics(
                heartRate = HealthConnectReader.permission(HeartRateRecord::class) in granted,
                energy = HealthConnectReader.permission(ActiveCaloriesBurnedRecord::class) in granted,
                steps = HealthConnectReader.permission(StepsRecord::class) in granted,
                distance = HealthConnectReader.permission(DistanceRecord::class) in granted,
            )
            if (database.training().profile() != null) {
                reconcile(HealthJournalMapping.canonicalActivities(getApplication(), dao.activities()))
            } else {
                HealthJournal.clear(database)
            }
        }
    }

    fun removeActivity(id: String): Job =
        viewModelScope.launch(Dispatchers.IO) {
            mutex.withLock {
                database.runInTransaction {
                    dao.remove(id)
                    reconcile(HealthJournalMapping.canonicalActivities(getApplication(), dao.activities()))
                }
            }
        }

    private fun clearImportedResults() {
        database.runInTransaction {
            HealthJournal.clear(database)
            dao.applySync(emptyList(), emptySet(), true, HealthSyncRow())
        }
    }

    private fun reconcile(mapped: List<dev.trainingplus.core.database.HealthJournalActivity>) {
        val rows = dao.activities().associateBy { it.id }
        HealthJournal.reconcile(database, mapped.mapNotNull { activity -> rows[activity.row.id]?.let { activity.copy(row = it) } })
    }

    /** Explicit user-confirmed association only; never edits manual scores, PRs or completions. */
    fun linkToManual(
        healthId: String,
        resultId: String?,
    ): Job =
        viewModelScope.launch(Dispatchers.IO) {
            mutex.withLock {
                try {
                    database.runInTransaction {
                        dao.link(healthId, resultId)
                        reconcile(HealthJournalMapping.canonicalActivities(getApplication(), dao.activities()))
                    }
                } catch (_: Exception) {
                    mutableState.update { it.copy(error = "link") }
                }
            }
        }

    override fun onCleared() {
        importJob?.cancel()
        database.close()
        super.onCleared()
    }
}
