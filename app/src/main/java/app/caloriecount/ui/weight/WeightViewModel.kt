package app.caloriecount.ui.weight

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.caloriecount.data.WeightRepository
import app.caloriecount.data.db.WeightEntry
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

class WeightViewModel(private val weights: WeightRepository) : ViewModel() {
    val entries: StateFlow<List<WeightEntry>> =
        weights.observeAll().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** Returns false (and logs nothing) when [input] is not a valid weight. */
    fun log(input: String, date: LocalDate): Boolean {
        val w = parseWeightInput(input) ?: return false
        viewModelScope.launch { weights.log(date, w) }
        return true
    }

    private var lastDeleted: WeightEntry? = null

    fun delete(entry: WeightEntry) {
        lastDeleted = entry
        viewModelScope.launch { weights.delete(entry.date) }
    }

    fun undoDelete() {
        val e = lastDeleted ?: return
        lastDeleted = null
        viewModelScope.launch { weights.log(e.date, e.weightLb) }
    }
}
