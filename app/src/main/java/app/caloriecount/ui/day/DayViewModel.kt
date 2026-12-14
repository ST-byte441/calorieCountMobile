package app.caloriecount.ui.day

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.caloriecount.data.DayRepository
import app.caloriecount.data.SuggestionAdd
import app.caloriecount.data.db.FoodEntry
import app.caloriecount.data.db.withServing
import app.caloriecount.domain.CalendarDay
import app.caloriecount.domain.DEFAULT_GOAL_CALORIES
import app.caloriecount.domain.DayItem
import app.caloriecount.domain.DayState
import app.caloriecount.domain.Today
import app.caloriecount.domain.parseServing
import app.caloriecount.ui.format.remainingText
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth

data class DayUiState(
    val date: LocalDate,
    val isToday: Boolean,
    val state: DayState,
    val entries: List<FoodEntry>,
    val items: List<DayItem>,
    val total: Int,
    val goal: Int,
    val isOver: Boolean,
    val remaining: String,
    val confirmAddOnFastDay: Boolean,
    val canGoNext: Boolean,
    val today: LocalDate,
)

data class CalendarUiState(
    val month: YearMonth,
    val days: List<CalendarDay>,
    val selected: LocalDate,
    val today: LocalDate,
) {
    val canGoNext: Boolean get() = month < YearMonth.from(today)
}

@OptIn(ExperimentalCoroutinesApi::class)
class DayViewModel(
    private val days: DayRepository,
    private val today: Today,
    initialDate: LocalDate,
) : ViewModel() {
    private val currentDate = MutableStateFlow(initialDate)
    private val currentToday = MutableStateFlow(today.date())
    private val confirmFlag = MutableStateFlow(false)
    /** The month the open calendar shows; null while it is closed. */
    private val calendarMonth = MutableStateFlow<YearMonth?>(null)
    private var lastDelete: Deferred<FoodEntry?>? = null

    val state: StateFlow<DayUiState> =
        combine(currentDate, currentToday) { d, t -> d to t }
            .flatMapLatest { (d, t) ->
                combine(days.observeDay(d), confirmFlag) { view, confirm ->
                    DayUiState(
                        date = d,
                        isToday = d == t,
                        state = view.state,
                        entries = view.entries,
                        items = view.items,
                        total = view.total,
                        goal = view.goal,
                        isOver = view.isOver,
                        remaining = remainingText(view.total, view.goal),
                        confirmAddOnFastDay = confirm,
                        canGoNext = d.isBefore(t),
                        today = t,
                    )
                }
            }
            .stateIn(viewModelScope, SharingStarted.Eagerly, placeholder(initialDate, currentToday.value))

    val calendar: StateFlow<CalendarUiState?> =
        combine(calendarMonth, currentDate, currentToday, ::Triple)
            .flatMapLatest { (month, selected, t) ->
                if (month == null) flowOf(null)
                else days.observeCalendar(month).map { CalendarUiState(month, it, selected, t) }
            }
            .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private fun placeholder(d: LocalDate, t: LocalDate) = DayUiState(
        date = d, isToday = d == t, state = DayState.EMPTY_TODAY, entries = emptyList(), items = emptyList(), total = 0,
        goal = DEFAULT_GOAL_CALORIES, isOver = false, remaining = remainingText(0, DEFAULT_GOAL_CALORIES),
        confirmAddOnFastDay = false, canGoNext = d.isBefore(t), today = t,
    )

    fun previousDay() = moveTo(currentDate.value.minusDays(1))

    fun nextDay() {
        if (currentDate.value.isBefore(currentToday.value)) moveTo(currentDate.value.plusDays(1))
    }

    fun openCalendar() { calendarMonth.value = YearMonth.from(currentDate.value) }

    fun closeCalendar() { calendarMonth.value = null }

    fun previousMonth() { calendarMonth.update { it?.minusMonths(1) } }

    fun nextMonth() {
        calendarMonth.update { if (it != null && it < YearMonth.from(currentToday.value)) it.plusMonths(1) else it }
    }

    fun pickDate(d: LocalDate) {
        if (d.isAfter(currentToday.value)) return
        closeCalendar()
        moveTo(d)
    }

    private fun moveTo(d: LocalDate) {
        confirmFlag.value = false
        currentDate.value = d
    }

    fun onResume() {
        val old = currentToday.value
        val now = today.date()
        if (now == old) return
        if (currentDate.value == old) currentDate.value = now
        currentToday.value = now
    }

    fun markFast() {
        val d = currentDate.value
        viewModelScope.launch { days.markFast(d) }
    }

    fun unmarkFast() {
        val d = currentDate.value
        viewModelScope.launch { days.unmarkFast(d) }
    }

    fun requestAddFood(): Boolean {
        if (state.value.state == DayState.FAST) {
            confirmFlag.value = true
            return false
        }
        return true
    }

    fun confirmAddOnFastDay() { confirmFlag.value = false }

    fun dismissFastDayConfirm() { confirmFlag.value = false }

    fun updateEntry(entry: FoodEntry, name: String, caloriesText: String, perText: String, amountText: String): Boolean {
        val trimmed = name.trim()
        val serving = parseServing(caloriesText, perText, amountText)
        if (trimmed.isEmpty() || serving == null) return false
        viewModelScope.launch { days.updateEntry(entry.copy(name = trimmed).withServing(serving)) }
        return true
    }

    fun changeAmount(entry: FoodEntry, delta: Int) {
        viewModelScope.launch { days.changeAmount(entry.id, delta) }
    }

    fun delete(entry: FoodEntry) {
        lastDelete = viewModelScope.async { days.deleteEntry(entry) }
    }

    fun undoDelete() {
        val delete = lastDelete ?: return
        lastDelete = null
        viewModelScope.launch { delete.await()?.let { days.restoreEntry(it) } }
    }

    fun undoAdded(add: SuggestionAdd) {
        viewModelScope.launch { days.undo(add) }
    }
}
