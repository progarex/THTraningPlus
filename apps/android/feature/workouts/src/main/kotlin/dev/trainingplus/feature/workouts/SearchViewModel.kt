package dev.trainingplus.feature.workouts

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.trainingplus.core.domain.ScoreRules
import dev.trainingplus.core.domain.SearchFilters
import dev.trainingplus.core.domain.SearchSort
import dev.trainingplus.core.domain.WorkoutSearch
import dev.trainingplus.core.model.LibraryWorkout
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn

data class SearchUiState(
    val query: String = "",
    val filters: SearchFilters = SearchFilters(),
    val sort: SearchSort = SearchSort.NAME,
    val results: List<LibraryWorkout> = emptyList(),
)

internal val EXPANSION_CATEGORIES = setOf("GIRL", "HERO", "HYROX_SIM", "FUNCTIONAL", "BODYBUILDING", "CALISTHENICS", "CYCLING", "ROWING")

@OptIn(FlowPreview::class)
class SearchViewModel(private val saved: SavedStateHandle) : ViewModel() {
    private val library = MutableStateFlow(LibraryState())
    val query = saved.getStateFlow("query", "")
    private val category = saved.getStateFlow<String?>("category", null)
    private val score = saved.getStateFlow<String?>("score", null)
    private val duration = saved.getStateFlow<String?>("duration", null)
    private val equipment = saved.getStateFlow<String?>("equipment", null)
    private val logged = saved.getStateFlow("logged", false)
    private val pr = saved.getStateFlow("pr", false)
    private val sort = saved.getStateFlow("sort", SearchSort.NAME.name)
    val selected = saved.getStateFlow<String?>("selected", null)
    val linkRequest = MutableStateFlow(0)
    val scrollIndex get() = saved.get<Int>("scrollIndex") ?: 0
    val scrollOffset get() = saved.get<Int>("scrollOffset") ?: 0
    private val secondary =
        combine(
            score,
            duration,
            equipment,
            logged,
            pr,
        ) { s, d, e, l, p -> SearchFilters(score = s, duration = d, equipment = e, logged = l, hasPr = p) }
    val state =
        combine(query.debounce(150), category, secondary, sort, library) { text, cat, other, ordering, data ->
            val filters = other.copy(category = cat)
            val groups = data.results.groupBy { it.workout.id }
            val counts = groups.mapValues { it.value.size }
            val last = groups.mapValues { it.value.maxOf { row -> row.savedAt } }
            val records =
                groups.filterValues { rows ->
                    rows.any { result -> result.blocks.indices.any { ScoreRules.isPr(result, it, rows) } }
                }.keys
            SearchUiState(
                text,
                filters,
                SearchSort.valueOf(ordering),
                WorkoutSearch.find(
                    data.workouts,
                    data.search,
                    text,
                    filters,
                    SearchSort.valueOf(ordering),
                    counts,
                    last,
                    records,
                ),
            )
        }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.Eagerly, SearchUiState(query.value))

    fun bind(state: LibraryState) {
        library.value = state
    }

    fun text(value: String) {
        saved["query"] = value
    }

    fun category(value: String?) {
        saved["category"] = if (category.value == value) null else value
    }

    fun filter(
        key: String,
        value: String?,
    ) {
        require(key in setOf("score", "duration", "equipment"))
        saved[key] = value
    }

    fun logged(value: Boolean) {
        saved["logged"] = value
    }

    fun pr(value: Boolean) {
        saved["pr"] = value
    }

    fun sort(value: SearchSort) {
        saved["sort"] = value.name
    }

    fun select(value: String?) {
        saved["selected"] = value
    }

    fun scroll(
        index: Int,
        offset: Int,
    ) {
        saved["scrollIndex"] = index
        saved["scrollOffset"] = offset
    }

    fun clear() {
        saved["query"] = ""
        saved["category"] = null
        saved["score"] = null
        saved["duration"] = null
        saved["equipment"] = null
        saved["logged"] = false
        saved["pr"] = false
    }

    fun deepLink(category: String?) {
        require(
            category == null || category in
                setOf("GIRL", "HERO", "CLASSIC", "HYROX_SIM", "RUNNING", "STRENGTH_TEST", "ENGINE") + EXPANSION_CATEGORIES,
        )
        saved["category"] = category
        saved["selected"] = null
        linkRequest.value += 1
    }
}
