package app.caloriecount.ui.day

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.caloriecount.data.DayRepository
import app.caloriecount.data.db.FoodEntry
import app.caloriecount.domain.DEFAULT_GOAL_CALORIES
import app.caloriecount.domain.DayState
import app.caloriecount.domain.Today
import app.caloriecount.ui.format.remainingText
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate

data class DayUiState(
    val date: LocalDate,
    val isToday: Boolean,
    val state: DayState,
    val entries: List<FoodEntry>,
    val total: Int,
    val goal: Int,
    val isOver: Boolean,
    val remaining: String,
    val confirmAddOnFastDay: Boolean,
    val canGoNext: Boolean,
)

@OptIn(ExperimentalCoroutinesApi::class)
class DayViewModel(
    private val days: DayRepository,
    private val today: Today,
    initialDate: LocalDate,
) : ViewModel() {
    private val currentDate = MutableStateFlow(initialDate)
    private val currentToday = MutableStateFlow(today.date())
    private val confirmFlag = MutableStateFlow(false)
    private var lastDeleted: FoodEntry? = null

    val state: StateFlow<DayUiState> =
        combine(currentDate, currentToday) { d, t -> d to t }
            .flatMapLatest { (d, t) ->
                combine(days.observeDay(d), confirmFlag) { view, confirm ->
                    DayUiState(
                        date = d,
                        isToday = d == t,
                        state = view.state,
                        entries = view.entries,
                        total = view.total,
                        goal = view.goal,
                        isOver = view.isOver,
                        remaining = remainingText(view.total, view.goal),
                        confirmAddOnFastDay = confirm,
                        canGoNext = d.isBefore(t),
                    )
                }
            }
            .stateIn(viewModelScope, SharingStarted.Eagerly, placeholder(initialDate, currentToday.value))

    private fun placeholder(d: LocalDate, t: LocalDate) = DayUiState(
        date = d, isToday = d == t, state = DayState.EMPTY_TODAY, entries = emptyList(), total = 0,
        goal = DEFAULT_GOAL_CALORIES, isOver = false, remaining = remainingText(0, DEFAULT_GOAL_CALORIES),
        confirmAddOnFastDay = false, canGoNext = d.isBefore(t),
    )

    fun previousDay() = moveTo(currentDate.value.minusDays(1))

    fun nextDay() {
        if (currentDate.value.isBefore(currentToday.value)) moveTo(currentDate.value.plusDays(1))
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

    fun updateEntry(entry: FoodEntry, name: String, caloriesText: String): Boolean {
        val trimmed = name.trim()
        val cal = caloriesText.trim().toIntOrNull()
        if (trimmed.isEmpty() || cal == null || cal !in 0..20000) return false
        viewModelScope.launch { days.updateEntry(entry.copy(name = trimmed, calories = cal)) }
        return true
    }

    fun delete(entry: FoodEntry) {
        lastDeleted = entry
        viewModelScope.launch { days.deleteEntry(entry) }
    }

    fun undoDelete() {
        val e = lastDeleted ?: return
        lastDeleted = null
        viewModelScope.launch { days.restoreEntry(e) }
    }

    fun undoAdded(entries: List<FoodEntry>) {
        viewModelScope.launch { entries.forEach { days.deleteEntry(it) } }
    }
}
