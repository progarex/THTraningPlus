package dev.trainingplus.feature.workouts

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import dev.trainingplus.core.database.DayAggregate
import dev.trainingplus.core.database.JournalDatabase
import dev.trainingplus.core.database.PeriodAggregate
import dev.trainingplus.core.database.TrainingResultRow
import dev.trainingplus.core.domain.WeeklyStatsUseCase
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import java.time.LocalDate
import java.time.YearMonth
import java.util.Locale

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
    val rolling = saved.getStateFlow("rolling", false)
    val calendar = saved.getStateFlow("calendar", false)
    val month = saved.getStateFlow("month", YearMonth.now().toString())
    val selectedDay = saved.getStateFlow<String?>("day", null)
    val detail = saved.getStateFlow<String?>("detail", null)
    private val today = MutableStateFlow(LocalDate.now())
    private val locale = MutableStateFlow(Locale.getDefault())
    private val periods = combine(today, locale, rolling) { date, language, roll -> WeeklyStatsUseCase.periods(date, language, roll) }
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

    fun monthRows(month: YearMonth): Flow<List<DayAggregate>> =
        database.dashboard().days(month.atDay(1).toString(), month.atEndOfMonth().toString())
            .catch { error.value = it.message ?: it.javaClass.simpleName }

    fun refreshClock() {
        today.value = LocalDate.now()
        locale.value = Locale.getDefault()
    }

    fun rolling(value: Boolean) {
        saved["rolling"] = value
    }

    fun calendar(value: Boolean) {
        saved["calendar"] = value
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
        saved["calendar"] = true
        saved["month"] = YearMonth.now().toString()
    }

    override fun onCleared() {
        database.close()
    }
}
