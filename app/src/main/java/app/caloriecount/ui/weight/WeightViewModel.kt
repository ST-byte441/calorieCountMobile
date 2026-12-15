package app.caloriecount.ui.weight

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.caloriecount.data.WeightRepository
import app.caloriecount.data.db.WeightLog
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate

/** Parses user-typed weight (trims, accepts ',' as decimal point); null unless within 50.0..1000.0 lb. */
fun parseWeightInput(s: String): Double? {
    val v = s.trim().replace(',', '.').toDoubleOrNull() ?: return null
    return v.takeIf { it.isFinite() && it in 50.0..1000.0 }
}

@OptIn(ExperimentalCoroutinesApi::class)
class WeightViewModel(private val weights: WeightRepository) : ViewModel() {
    private val day = MutableStateFlow(LocalDate.now())

    /** The weigh-ins of the shown day. */
    val entries: StateFlow<List<WeightLog>> =
        day.flatMapLatest { weights.observeDay(it) }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    fun show(date: LocalDate) { day.value = date }

    /** Returns false (and logs nothing) when [input] is not a valid weight. */
    fun log(input: String, date: LocalDate, minuteOfDay: Int? = null): Boolean {
        val w = parseWeightInput(input) ?: return false
        viewModelScope.launch { weights.add(date, minuteOfDay, w) }
        return true
    }

    /** Changes only the weight; the date and time stay as saved. Returns false when [input] is not a valid weight. */
    fun update(id: Long, input: String): Boolean {
        val w = parseWeightInput(input) ?: return false
        viewModelScope.launch { weights.updateWeight(id, w) }
        return true
    }

    private var lastDeleted: WeightLog? = null

    fun delete(entry: WeightLog) {
        lastDeleted = entry
        viewModelScope.launch { weights.delete(entry.id) }
    }

    fun undoDelete() {
        val e = lastDeleted ?: return
        lastDeleted = null
        viewModelScope.launch { weights.restore(e) }
    }
}
