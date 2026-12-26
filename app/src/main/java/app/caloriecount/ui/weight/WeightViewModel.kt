package app.caloriecount.ui.weight

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.caloriecount.data.WeightRepository
import app.caloriecount.data.db.WeightLog
import app.caloriecount.domain.LocalClock
import app.caloriecount.domain.Today
import app.caloriecount.domain.lastOfDay
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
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
    /** The day the screen treats as today; it moves on when the screen resumes on a new day. */
    val today: LocalDate = date,
)

/** Sent after a weigh-in is written. */
data class Saved(val logId: Long, val weightLb: Double)

@OptIn(ExperimentalCoroutinesApi::class)
class WeightViewModel(
    private val weights: WeightRepository,
    private val today: Today,
    private val clock: LocalClock,
) : ViewModel() {
    /** The selected day and the day it's judged against, changed together so they never disagree. */
    private data class Selection(val date: LocalDate, val today: LocalDate)

    private val selection = MutableStateFlow(today.date().let { Selection(it, it) })

    val state: StateFlow<WeightUiState> = selection.flatMapLatest { s ->
        weights.observeDay(s.date).map { logs ->
            WeightUiState(
                date = s.date,
                isToday = s.date == s.today,
                canGoForward = s.date < s.today,
                logs = logs,
                shown = lastOfDay(logs),
                today = s.today,
            )
        }
    }.stateIn(
        viewModelScope,
        SharingStarted.Eagerly,
        today.date().let { WeightUiState(it, true, false, emptyList(), null, it) },
    )

    private val _saved = MutableSharedFlow<Saved>(extraBufferCapacity = 16)
    val saved: SharedFlow<Saved> = _saved

    private val _editFailed = MutableSharedFlow<Unit>(extraBufferCapacity = 16)

    /** Sent when an edit finds its weigh-in gone (deleted meanwhile), so nothing was saved. */
    val editFailed: SharedFlow<Unit> = _editFailed

    /** The clock's current date and time, for the sheet's live time. */
    fun now(): LocalDateTime = clock.now()

    /** On a new day, moves "today" on, and the selection with it when it was on the old today. */
    fun onResume() {
        val now = today.date()
        selection.update { s ->
            when {
                now == s.today -> s
                s.date == s.today -> Selection(now, now)
                else -> Selection(minOf(s.date, now), now)
            }
        }
    }

    /** For when the tab is opened from another one. */
    fun showToday() {
        selection.value = today.date().let { Selection(it, it) }
    }

    fun previousDay() = selection.update { it.copy(date = it.date.minusDays(1)) }

    fun nextDay() = selection.update { if (it.date < it.today) it.copy(date = it.date.plusDays(1)) else it }

    fun selectDate(d: LocalDate) = selection.update { it.copy(date = minOf(d, it.today)) }

    /** Saves with the clock's date and time, and moves the selection to that date. False for invalid input. */
    fun addNow(input: String): Boolean {
        val w = parseWeightInput(input) ?: return false
        val now = clock.now()
        val date = now.toLocalDate()
        selection.update { Selection(date, maxOf(it.today, date)) }
        viewModelScope.launch {
            val row = weights.add(date, now.hour * 60 + now.minute, w)
            _saved.emit(Saved(row.id, row.weightLb))
        }
        return true
    }

    /** Saves a weigh-in with no time on [date]. False, writing nothing, for invalid input or a date after today. */
    fun addUntimed(input: String, date: LocalDate): Boolean {
        val w = parseWeightInput(input) ?: return false
        if (date > today.date()) return false
        viewModelScope.launch {
            val row = weights.add(date, null, w)
            _saved.emit(Saved(row.id, row.weightLb))
        }
        return true
    }

    /**
     * Changes only the weight; the date and time stay as saved. False for invalid input. Sends [saved], or
     * [editFailed] when the weigh-in no longer exists.
     */
    fun editWeight(log: WeightLog, input: String): Boolean {
        val w = parseWeightInput(input) ?: return false
        viewModelScope.launch {
            val stored = weights.updateWeight(log.id, w)
            if (stored != null) _saved.emit(Saved(log.id, stored)) else _editFailed.emit(Unit)
        }
        return true
    }

    private var lastDelete: Pair<WeightLog, Job>? = null

    fun delete(log: WeightLog) {
        lastDelete = log to viewModelScope.launch { weights.delete(log.id) }
    }

    /**
     * Puts the last deleted weigh-in back with its id, date and time, whatever day is selected now. Waits for the
     * delete to finish first, so the two can't run out of order.
     */
    fun undoDelete() {
        val (log, delete) = lastDelete ?: return
        lastDelete = null
        viewModelScope.launch {
            delete.join()
            weights.restore(log)
        }
    }
}
