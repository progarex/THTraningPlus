package dev.trainingplus.feature.workouts

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import dev.trainingplus.core.database.DayAggregate
import dev.trainingplus.core.database.JournalDatabase
import dev.trainingplus.core.database.PeriodAggregate
import dev.trainingplus.core.database.TrainingResultRow
import dev.trainingplus.core.domain.RunPoint
import dev.trainingplus.core.domain.RunTrack
import dev.trainingplus.core.domain.WeeklyStatsUseCase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

data class DashboardState(
    val latest: TrainingResultRow? = null,
    val current: PeriodAggregate = PeriodAggregate(0, 0, 0, 0.0, 0, 0),
    val previous: PeriodAggregate = PeriodAggregate(0, 0, 0, 0.0, 0, 0),
    val days: List<DayAggregate> = emptyList(),
    val previousDays: List<DayAggregate> = emptyList(),
)

@OptIn(ExperimentalCoroutinesApi::class)
class DashboardViewModel(application: Application, private val saved: SavedStateHandle) : AndroidViewModel(application) {
    private val database = JournalDatabase.open(application)
    val error = MutableStateFlow<String?>(null)
    val periodDays = saved.getStateFlow("periodDays", 7)
    val calendar = saved.getStateFlow("calendar", false)
    val records = saved.getStateFlow("records", false)
    val month = saved.getStateFlow("month", YearMonth.now().toString())
    val selectedDay = saved.getStateFlow<String?>("day", null)
    val detail = saved.getStateFlow<String?>("detail", null)
    private val today = MutableStateFlow(LocalDate.now())
    private val periods = combine(today, periodDays) { date, days -> WeeklyStatsUseCase.rollingPeriods(date, days) }
    private val aggregates =
        periods.flatMapLatest { period ->
            combine(
                database.dashboard().period(period.current.start.toString(), period.current.end.toString()),
                database.dashboard().period(period.previous.start.toString(), period.previous.end.toString()),
                database.dashboard().days(period.current.start.toString(), period.current.end.toString()),
                database.dashboard().days(period.previous.start.toString(), period.previous.end.toString()),
            ) { current, previous, days, previousDays ->
                DashboardState(
                    current = current,
                    previous = previous,
                    days = days,
                    previousDays = previousDays,
                )
            }
        }
    val state =
        combine(database.dashboard().latest(), aggregates) { last, aggregate -> aggregate.copy(latest = last) }
            .catch { error.value = it.message ?: it.javaClass.simpleName }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), DashboardState())
    val firstDate =
        database.dashboard().firstDate().catch { error.value = it.message ?: it.javaClass.simpleName }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)
    val activeDates =
        today.flatMapLatest { database.dashboard().days("0001-01-01", it.toString()) }
            .catch { error.value = it.message ?: it.javaClass.simpleName }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val sports =
        periods.flatMapLatest {
            database.dashboard().sports(it.current.start.toString(), it.current.end.toString())
        }.catch { error.value = it.message ?: it.javaClass.simpleName }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val day =
        selectedDay.flatMapLatest { date ->
            database.dashboard().day(date ?: "")
        }.catch { error.value = it.message ?: it.javaClass.simpleName }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /** Finished GPS tracks with their points, loaded only while the personal-bests view is open. */
    val runTracks =
        records.flatMapLatest { open ->
            if (!open) {
                flowOf(emptyList())
            } else {
                database.tracking().observe().map { rows ->
                    rows.filter { it.status == "FINISHED" && it.discardedAt == null && it.distanceM > 0 }.map { row ->
                        val zone = row.zoneId?.let { runCatching { ZoneId.of(it) }.getOrNull() } ?: ZoneId.systemDefault()
                        RunTrack(
                            id = row.id,
                            date = Instant.ofEpochMilli(row.startedAt).atZone(zone).toLocalDate().toString(),
                            distanceM = row.distanceM,
                            movingMs = row.movingMs ?: 0L,
                            points =
                                database.tracking().points(row.id).mapNotNull { point ->
                                    val distance = point.distanceM ?: return@mapNotNull null
                                    RunPoint(distance, point.movingMs ?: return@mapNotNull null)
                                },
                            sport = row.sport,
                        )
                    }
                }.flowOn(Dispatchers.IO)
            }
        }.catch { error.value = it.message ?: it.javaClass.simpleName }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun monthRows(month: YearMonth): Flow<List<DayAggregate>> =
        database.dashboard().days(month.atDay(1).toString(), month.atEndOfMonth().toString())
            .catch { error.value = it.message ?: it.javaClass.simpleName }

    fun refreshClock() {
        today.value = LocalDate.now()
    }

    fun periodDays(value: Int) {
        require(value in setOf(7, 30, 90))
        saved["periodDays"] = value
    }

    fun calendar(value: Boolean) {
        saved["records"] = false
        saved["calendar"] = value
    }

    fun records() {
        saved["calendar"] = false
        saved["records"] = true
    }

    fun month(value: YearMonth) {
        saved["month"] = value.toString()
    }

    fun day(value: String?) {
        saved["day"] = value
    }

    fun detail(value: String?) {
        saved["detail"] = value
    }

    fun currentCalendar() {
        saved["records"] = false
        saved["calendar"] = true
        saved["month"] = YearMonth.now().toString()
    }

    override fun onCleared() {
        database.close()
    }
}
