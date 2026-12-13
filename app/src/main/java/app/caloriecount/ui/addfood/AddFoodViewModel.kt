package app.caloriecount.ui.addfood

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.caloriecount.data.DayRepository
import app.caloriecount.data.NewEntry
import app.caloriecount.data.SuggestionRepository
import app.caloriecount.data.db.EntrySource
import app.caloriecount.data.db.FoodEntry
import app.caloriecount.domain.Suggestion
import app.caloriecount.llm.CalorieEstimator
import app.caloriecount.llm.EstimateError
import app.caloriecount.llm.EstimateResult
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate

data class ReviewItem(val name: String, val caloriesText: String) {
    val isValid: Boolean
        get() = name.isNotBlank() && caloriesText.trim().toIntOrNull()?.let { it in 0..20000 } == true
}

sealed interface AddFoodMode {
    data object Input : AddFoodMode
    data object Estimating : AddFoodMode
    data class Review(val items: List<ReviewItem>) : AddFoodMode
    data object Saved : AddFoodMode
}

data class AddFoodUiState(
    val text: String,
    val manualCalories: String,
    val suggestions: List<Suggestion>,
    val quickAdd: List<Suggestion>,
    val mode: AddFoodMode,
    val error: String?,
    val canSave: Boolean,
    val showManual: Boolean = false,
)

private const val SUGGEST_DEBOUNCE_MS = 150L

class AddFoodViewModel(
    private val date: LocalDate,
    private val days: DayRepository,
    private val suggestionRepo: SuggestionRepository,
    private val estimator: CalorieEstimator,
) : ViewModel() {
    private val _state = MutableStateFlow(compute(AddFoodUiState("", "", emptyList(), emptyList(), AddFoodMode.Input, null, false)))
    val state: StateFlow<AddFoodUiState> = _state.asStateFlow()

    private val _lastAdded = MutableStateFlow<List<FoodEntry>>(emptyList())
    /** Rows inserted by the most recent one-tap suggestion add; the Day screen offers Undo for them. */
    val lastAdded: StateFlow<List<FoodEntry>> = _lastAdded.asStateFlow()

    private var suggestJob: Job? = null
    private var estimateJob: Job? = null
    private var saving = false
    private var generation = 0

    init {
        loadQuickAdd()
    }

    private fun loadQuickAdd() {
        val gen = generation
        viewModelScope.launch {
            val quick = suggestionRepo.quickAdd()
            if (gen == generation) update { it.copy(quickAdd = quick) }
        }
    }

    /** Returns to a fresh Input state; call whenever the sheet closes so the next opening starts clean. */
    fun reset() {
        suggestJob?.cancel()
        estimateJob?.cancel()
        generation++
        saving = false
        _lastAdded.value = emptyList()
        _state.value = compute(AddFoodUiState("", "", emptyList(), emptyList(), AddFoodMode.Input, null, false))
        loadQuickAdd()
    }

    private fun compute(s: AddFoodUiState): AddFoodUiState {
        val ok = when (val m = s.mode) {
            is AddFoodMode.Review -> m.items.isNotEmpty() && m.items.all { it.isValid }
            AddFoodMode.Input -> s.text.isNotBlank() && ReviewItem(s.text, s.manualCalories).isValid
            else -> false
        }
        return s.copy(canSave = ok)
    }

    private fun update(f: (AddFoodUiState) -> AddFoodUiState) = _state.update { compute(f(it)) }

    fun onTextChange(s: String) {
        update { it.copy(text = s, error = null) }
        suggestJob?.cancel()
        suggestJob = viewModelScope.launch {
            delay(SUGGEST_DEBOUNCE_MS)
            val result = suggestionRepo.suggest(s)
            update { it.copy(suggestions = result) }
        }
    }

    fun showManualField() = update { it.copy(showManual = true) }

    fun onManualCaloriesChange(s: String) = update { it.copy(manualCalories = s, error = null) }

    fun estimate() {
        val st = _state.value
        if (st.mode != AddFoodMode.Input || st.text.isBlank()) return
        update { it.copy(mode = AddFoodMode.Estimating, error = null) }
        estimateJob = viewModelScope.launch {
            when (val r = estimator.estimate(st.text.trim())) {
                is EstimateResult.Success -> update {
                    it.copy(mode = AddFoodMode.Review(r.items.map { i -> ReviewItem(i.name, i.calories.toString()) }))
                }
                is EstimateResult.Failure -> update { it.copy(mode = AddFoodMode.Input, error = errorCopy(r.error), showManual = true) }
            }
        }
    }

    fun editItem(index: Int, item: ReviewItem) = updateReview { list ->
        if (index in list.indices) list.toMutableList().also { it[index] = item } else list
    }

    fun removeItem(index: Int) = updateReview { list ->
        if (index in list.indices) list.toMutableList().also { it.removeAt(index) } else list
    }

    private fun updateReview(f: (List<ReviewItem>) -> List<ReviewItem>) = update {
        val m = it.mode
        if (m is AddFoodMode.Review) it.copy(mode = AddFoodMode.Review(f(m.items))) else it
    }

    fun save() {
        val st = _state.value
        if (!st.canSave) return
        val (items, source) = when (val m = st.mode) {
            is AddFoodMode.Review -> m.items.map { NewEntry(it.name.trim(), it.caloriesText.trim().toInt()) } to EntrySource.LLM
            AddFoodMode.Input -> listOf(NewEntry(st.text.trim(), st.manualCalories.trim().toInt())) to EntrySource.MANUAL
            else -> return
        }
        if (saving) return
        saving = true
        val gen = generation
        viewModelScope.launch {
            try {
                days.addEntries(date, items, source)
                // Entries stay saved even if the sheet was reset meanwhile; only touch state for the same opening.
                if (gen == generation) update { it.copy(mode = AddFoodMode.Saved) }
            } catch (e: Throwable) {
                if (gen == generation) saving = false
                throw e
            }
        }
    }

    fun addSuggestion(s: Suggestion) {
        if (saving || _state.value.mode != AddFoodMode.Input) return
        saving = true
        val gen = generation
        viewModelScope.launch {
            try {
                val added = days.addEntries(date, listOf(NewEntry(s.name, s.calories)), EntrySource.MANUAL)
                if (gen == generation) {
                    _lastAdded.value = added
                    update { it.copy(mode = AddFoodMode.Saved) }
                }
            } catch (e: Throwable) {
                if (gen == generation) saving = false
                throw e
            }
        }
    }

    fun hideSuggestion(s: Suggestion) {
        viewModelScope.launch {
            suggestionRepo.hide(s.name)
            update { st ->
                st.copy(
                    suggestions = st.suggestions.filterNot { it.name == s.name },
                    quickAdd = st.quickAdd.filterNot { it.name == s.name },
                )
            }
        }
    }

    private fun errorCopy(e: EstimateError) = when (e) {
        EstimateError.NO_KEY -> "Add your Anthropic API key in Settings to use AI estimates."
        EstimateError.AUTH -> "Your API key was rejected. Check it in Settings."
        EstimateError.NETWORK -> "Couldn't reach the AI service. Check your connection or enter calories yourself."
        EstimateError.RATE_LIMITED -> "The AI service is busy. Try again in a moment."
        EstimateError.SERVER, EstimateError.BAD_RESPONSE -> "Couldn't get an estimate. Try rephrasing or enter calories yourself."
    }
}
