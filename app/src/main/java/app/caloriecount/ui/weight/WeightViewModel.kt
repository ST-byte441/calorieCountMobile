package app.caloriecount.ui.weight

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.caloriecount.data.WeightRepository
import app.caloriecount.data.db.WeightLog
import app.caloriecount.domain.LocalClock
import app.caloriecount.domain.Today
import app.caloriecount.domain.lastOfDay
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalDateTime

/** Parses user-typed weight (trims, accepts ',' as decimal point); null unless within 50.0..1000.0 lb. */
fun parseWeightInput(s: String): Double? {
    val v = s.trim().replace(',', '.').toDoubleOrNull() ?: return null
    return v.takeIf { it.isFinite() && it in 50.0..1000.0 }
}

/** The selected day, its weigh-ins in order, and the one the scale shows (the last of the day). */
data class WeightUiState(
    val date: LocalDate,
    val isToday: Boolean,
    val canGoForward: Boolean,
    val logs: List<WeightLog>,
    val shown: WeightLog?,
)

/** Sent after a weigh-in is written. */
data class Saved(val logId: Long, val weightLb: Double)

@OptIn(ExperimentalCoroutinesApi::class)
class WeightViewModel(
    private val weights: WeightRepository,
    private val today: Today,
    private val clock: LocalClock,
) : ViewModel() {
    private val selected = MutableStateFlow(today.date())

    val state: StateFlow<WeightUiState> = selected.flatMapLatest { d -> weights.observeDay(d).map { d to it } }.map { (date, logs) ->
        val todayDate = today.date()
        WeightUiState(
            date = date,
            isToday = date == todayDate,
            canGoForward = date < todayDate,
            logs = logs,
            shown = lastOfDay(logs),
        )
    }.stateIn(
        viewModelScope,
        SharingStarted.Eagerly,
        today.date().let { WeightUiState(it, true, false, emptyList(), null) },
    )

    private val _saved = MutableSharedFlow<Saved>(extraBufferCapacity = 16)
    val saved: SharedFlow<Saved> = _saved

    /** The clock's current date and time, for the sheet's live time and for knowing which day is today. */
    fun now(): LocalDateTime = clock.now()

    fun previousDay() { selected.value = selected.value.minusDays(1) }

    fun nextDay() {
        if (selected.value < today.date()) selected.value = selected.value.plusDays(1)
    }

    fun selectDate(d: LocalDate) { selected.value = minOf(d, today.date()) }

    /** Saves with the clock's date and time, and moves the selection to that date. False for invalid input. */
    fun addNow(input: String): Boolean {
        val w = parseWeightInput(input) ?: return false
        val now = clock.now()
        selected.value = now.toLocalDate()
        viewModelScope.launch {
            val row = weights.add(now.toLocalDate(), now.hour * 60 + now.minute, w)
            _saved.emit(Saved(row.id, row.weightLb))
        }
        return true
    }

    /** Saves a weigh-in with no time on [date]. False, writing nothing, for invalid input or a date after today. */
    fun addUntimed(input: String, date: LocalDate): Boolean {
        val w = parseWeightInput(input) ?: return false
        if (date > today.date()) return false
        val d = date
        viewModelScope.launch {
            val row = weights.add(d, null, w)
            _saved.emit(Saved(row.id, row.weightLb))
        }
        return true
    }

    /** Changes only the weight; the date and time stay as saved. False for invalid input. */
    fun editWeight(log: WeightLog, input: String): Boolean {
        val w = parseWeightInput(input) ?: return false
        viewModelScope.launch {
            weights.updateWeight(log.id, w)?.let { _saved.emit(Saved(log.id, it)) }
        }
        return true
    }

    private var lastDeleted: WeightLog? = null

    fun delete(log: WeightLog) {
        lastDeleted = log
        viewModelScope.launch { weights.delete(log.id) }
    }

    /** Puts the last deleted weigh-in back with its id, date and time, whatever day is selected now. */
    fun undoDelete() {
        val e = lastDeleted ?: return
        lastDeleted = null
        viewModelScope.launch { weights.restore(e) }
    }
}
