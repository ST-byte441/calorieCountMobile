package app.caloriecount.ui.trends

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.caloriecount.data.DayRepository
import app.caloriecount.data.WeightRepository
import app.caloriecount.domain.Period
import app.caloriecount.domain.Today
import app.caloriecount.domain.TrendRange
import app.caloriecount.domain.firstOfEachDay
import app.caloriecount.domain.periodContaining
import app.caloriecount.domain.periodStats
import app.caloriecount.domain.shift
import app.caloriecount.domain.totalChangeLb
import app.caloriecount.domain.wholeWeeks
import app.caloriecount.settings.SettingsStore
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update

@OptIn(ExperimentalCoroutinesApi::class)
class TrendsViewModel(
    private val days: DayRepository,
    private val weights: WeightRepository,
    private val settings: SettingsStore,
    private val today: Today,
) : ViewModel() {
    private data class Selection(val range: TrendRange, val period: Period)

    private val selection = MutableStateFlow(
        today.date().let { Selection(TrendRange.WEEK, periodContaining(TrendRange.WEEK, it)) },
    )

    private fun containsToday(p: Period): Boolean = today.date().let { !it.isBefore(p.start) && !it.isAfter(p.end) }

    val state: StateFlow<TrendsUiState> = selection.flatMapLatest { sel ->
        combine(
            // Whole weeks, so avg/week sees all 7 days of a week at either edge.
            days.observeSummaries(sel.period.wholeWeeks()),
            weights.observeBetween(sel.period),
            settings.settings,
            weights.observeFirstAndLast(),
        ) { summaries, ws, s, (first, last) ->
            val stats = periodStats(sel.range, sel.period, summaries, ws)
            TrendsUiState(
                range = sel.range,
                period = sel.period,
                label = periodLabel(sel.range, sel.period),
                bars = calorieBars(summaries.filter { !it.date.isBefore(sel.period.start) && !it.date.isAfter(sel.period.end) }),
                weights = firstOfEachDay(ws),
                goalWeightLb = s.goalWeightLb,
                tiles = statTiles(sel.range, stats),
                counts = countsText(stats),
                weightTiles = weightTiles(totalChangeLb(first, last), stats),
                weightRate = weightRateText(sel.range, stats),
                canGoForward = sel.period.end.isBefore(today.date()),
            )
        }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, initialState())

    private fun initialState(): TrendsUiState {
        val sel = selection.value
        return TrendsUiState(
            sel.range, sel.period, periodLabel(sel.range, sel.period), emptyList(), emptyList(), null, emptyList(), null,
            emptyList(), null, canGoForward = false,
        )
    }

    fun setRange(r: TrendRange) {
        selection.value = Selection(r, periodContaining(r, today.date()))
    }

    /** Back to the period containing today, in the range already chosen. For when the tab is opened from another one. */
    fun showToday() = setRange(selection.value.range)

    fun previous() = selection.update { it.copy(period = it.period.shift(it.range, -1)) }

    fun next() = selection.update {
        if (containsToday(it.period) || it.period.start.isAfter(today.date())) it
        else it.copy(period = it.period.shift(it.range, 1))
    }
}
