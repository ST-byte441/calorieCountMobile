package app.caloriecount.ui.addfood

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.caloriecount.data.DayRepository
import app.caloriecount.data.NewEntry
import app.caloriecount.data.SuggestionAdd
import app.caloriecount.data.SuggestionRepository
import app.caloriecount.data.TagRepository
import app.caloriecount.data.db.EntrySource
import app.caloriecount.data.db.FoodTag
import app.caloriecount.domain.Serving
import app.caloriecount.domain.Suggestion
import app.caloriecount.domain.parseServing
import app.caloriecount.llm.CalorieEstimator
import app.caloriecount.llm.EstimateError
import app.caloriecount.llm.EstimateResult
import app.caloriecount.llm.EstimatedItem
import app.caloriecount.ui.common.servingTexts
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate

data class ReviewItem(
    val name: String, val caloriesText: String, val perText: String = "", val amountText: String = "",
    val tagId: Long? = null,
) {
    val serving: Serving? get() = parseServing(caloriesText, perText, amountText)
    val isValid: Boolean get() = name.isNotBlank() && serving != null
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
    val manualPer: String = "",
    val manualAmount: String = "",
    val manualTagId: Long? = null,
    val tags: List<FoodTag> = emptyList(),
) {
    /** What the manual fields describe. */
    val manualItem: ReviewItem get() = ReviewItem(text, manualCalories, manualPer, manualAmount, manualTagId)
}

private const val SUGGEST_DEBOUNCE_MS = 150L

class AddFoodViewModel(
    private val date: LocalDate,
    private val days: DayRepository,
    private val suggestionRepo: SuggestionRepository,
    private val estimator: CalorieEstimator,
    private val tagRepo: TagRepository,
    /** The folder everything is added to; null adds outside folders. */
    private val folderId: Long? = null,
) : ViewModel() {
    private val _state = MutableStateFlow(compute(AddFoodUiState("", "", emptyList(), emptyList(), AddFoodMode.Input, null, false)))
    val state: StateFlow<AddFoodUiState> = _state.asStateFlow()

    private val _lastAdded = MutableStateFlow<SuggestionAdd?>(null)
    /** The most recent one-tap suggestion add; the Day screen offers Undo for it. */
    val lastAdded: StateFlow<SuggestionAdd?> = _lastAdded.asStateFlow()

    private var suggestJob: Job? = null
    private var estimateJob: Job? = null
    private var saving = false
    private var generation = 0
    /** True once the owner has chosen the manual fields' tag (even None) in this opening. */
    private var tagPicked = false

    init {
        loadQuickAdd()
        viewModelScope.launch { tagRepo.observeAll().collect { list -> update { it.copy(tags = list) } } }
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
        tagPicked = false
        _lastAdded.value = null
        _state.value = compute(AddFoodUiState("", "", emptyList(), emptyList(), AddFoodMode.Input, null, false, tags = _state.value.tags))
        loadQuickAdd()
    }

    private fun compute(s: AddFoodUiState): AddFoodUiState {
        val ok = when (val m = s.mode) {
            is AddFoodMode.Review -> m.items.isNotEmpty() && m.items.all { it.isValid }
            AddFoodMode.Input -> s.manualItem.isValid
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
            if (!tagPicked) {
                val remembered = days.rememberedTag(s)
                if (!tagPicked) update { it.copy(manualTagId = remembered) }
            }
        }
    }

    fun showManualField() = update { it.copy(showManual = true) }

    fun onManualCaloriesChange(s: String) = update { it.copy(manualCalories = s, error = null) }

    fun onManualPerChange(s: String) = update { it.copy(manualPer = s, error = null) }

    fun onManualAmountChange(s: String) = update { it.copy(manualAmount = s, error = null) }

    /** The owner's choice, which stays when the name changes. */
    fun onManualTagChange(id: Long?) {
        tagPicked = true
        update { it.copy(manualTagId = id) }
    }

    /** Opens [s] in the manual fields instead of adding it. */
    fun editSuggestion(s: Suggestion) {
        onTextChange(s.name)
        tagPicked = true
        val (calories, per, amount) = servingTexts(s.serving)
        update { it.copy(manualCalories = calories, manualPer = per, manualAmount = amount, showManual = true, manualTagId = s.tagId) }
    }

    fun estimate() {
        val st = _state.value
        if (st.mode != AddFoodMode.Input || st.text.isBlank()) return
        update { it.copy(mode = AddFoodMode.Estimating, error = null) }
        estimateJob = viewModelScope.launch {
            val tags = tagRepo.observeAll().first()
            when (val r = estimator.estimate(st.text.trim(), tags.map { it.name })) {
                is EstimateResult.Success -> {
                    val items = r.items.map { i -> reviewItem(i, tags) }
                    update { it.copy(mode = AddFoodMode.Review(items)) }
                }
                is EstimateResult.Failure -> update { it.copy(mode = AddFoodMode.Input, error = errorCopy(r.error), showManual = true) }
            }
        }
    }

    private suspend fun reviewItem(i: EstimatedItem, tags: List<FoodTag>): ReviewItem {
        val (calories, per, amount) = servingTexts(i.serving)
        val guess = i.tag?.let { name -> tags.firstOrNull { it.name.equals(name, ignoreCase = true) }?.id }
        return ReviewItem(i.name, calories, per, amount, days.rememberedTag(i.name) ?: guess)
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
        val (reviewed, source) = when (val m = st.mode) {
            is AddFoodMode.Review -> m.items to EntrySource.LLM
            AddFoodMode.Input -> listOf(st.manualItem) to EntrySource.MANUAL
            else -> return
        }
        val items = reviewed.map { NewEntry(it.name.trim(), it.serving ?: return, it.tagId) }
        if (saving) return
        saving = true
        val gen = generation
        viewModelScope.launch {
            try {
                days.addEntries(date, items, source, folderId)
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
                val added = days.addSuggestion(date, s.name, s.serving, folderId, s.tagId)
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
