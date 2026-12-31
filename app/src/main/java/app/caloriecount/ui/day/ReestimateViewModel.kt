package app.caloriecount.ui.day

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.caloriecount.data.DayRepository
import app.caloriecount.data.NewEntry
import app.caloriecount.data.ReplacedFolder
import app.caloriecount.data.TagRepository
import app.caloriecount.data.db.FoodEntry
import app.caloriecount.data.db.FoodTag
import app.caloriecount.data.db.FoodTagGroup
import app.caloriecount.data.db.serving
import app.caloriecount.llm.CalorieEstimator
import app.caloriecount.llm.EstimateResult
import app.caloriecount.llm.EstimatedItem
import app.caloriecount.llm.errorCopy
import app.caloriecount.ui.addfood.ReviewItem
import app.caloriecount.ui.addfood.reviewItem
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Shown when the folder was deleted or ungrouped while the sheet was open. */
const val FOLDER_GONE = "This folder no longer exists, so nothing was changed."

sealed interface ReestimateMode {
    data object Input : ReestimateMode
    data object Estimating : ReestimateMode
    data class Review(val items: List<ReviewItem>) : ReestimateMode
    data class Saved(val replaced: ReplacedFolder) : ReestimateMode
}

data class ReestimateUiState(
    val folderName: String,
    /** The folder's foods, shown read-only before sending. */
    val current: List<FoodEntry>,
    val correction: String,
    val mode: ReestimateMode,
    val error: String?,
    val tags: List<FoodTag> = emptyList(),
    val tagGroups: List<FoodTagGroup> = emptyList(),
) {
    val canSend: Boolean get() = mode == ReestimateMode.Input && current.isNotEmpty()
    val canSave: Boolean get() = (mode as? ReestimateMode.Review)?.items?.let { it.isNotEmpty() && it.all(ReviewItem::isValid) } == true
}

/** The re-estimate sheet for [folderId]. Nothing is saved until [save]; call [reset] whenever the sheet closes. */
class ReestimateViewModel(
    private val folderId: Long,
    private val days: DayRepository,
    private val tags: TagRepository,
    private val estimator: CalorieEstimator,
) : ViewModel() {
    private val _state = MutableStateFlow(ReestimateUiState("", emptyList(), "", ReestimateMode.Input, null))
    val state: StateFlow<ReestimateUiState> = _state.asStateFlow()
    private var saving = false
    private var loadJob: Job? = null
    private var estimateJob: Job? = null
    /** Counts openings, so work from an earlier one never changes the state of a later one. */
    private var generation = 0

    init { load() }

    private fun load() {
        val gen = generation
        loadJob = viewModelScope.launch {
            val tagRows = tags.observeAll().first()
            val groups = tags.observeGroups().first()
            val loaded = days.folderWithFoods(folderId)
            if (gen != generation) return@launch
            _state.update {
                if (loaded == null) it.copy(tags = tagRows, tagGroups = groups, error = FOLDER_GONE)
                else it.copy(folderName = loaded.first.name, current = loaded.second, tags = tagRows, tagGroups = groups)
            }
        }
    }

    /**
     * Starts over from the folder as it is now. Stops a running estimate, so a closed sheet makes no AI request.
     * A save already started still finishes.
     */
    fun reset() {
        generation++
        loadJob?.cancel()
        estimateJob?.cancel()
        _state.value = ReestimateUiState("", emptyList(), "", ReestimateMode.Input, null)
        load()
    }

    fun onCorrectionChange(s: String) = _state.update { it.copy(correction = s, error = null) }

    /** Sends the folder's foods as they are now, with the correction, which may be empty. */
    fun estimate() {
        if (!_state.value.canSend) return
        _state.update { it.copy(mode = ReestimateMode.Estimating, error = null) }
        estimateJob = viewModelScope.launch {
            val tagRows = tags.observeAll().first()
            val loaded = days.folderWithFoods(folderId)
            if (loaded == null) {
                _state.update { it.copy(mode = ReestimateMode.Input, current = emptyList(), error = FOLDER_GONE) }
                return@launch
            }
            val current = loaded.second
            val names = tagRows.associate { it.id to it.name }
            val items = current.map { EstimatedItem(it.name, it.serving, it.tagId?.let(names::get)) }
            val correction = _state.value.correction
            when (val r = estimator.reestimate(items, correction.trim(), tagRows.map { it.name })) {
                is EstimateResult.Success -> {
                    val review = r.items.map { reviewItem(it, tagRows, days) }
                    _state.update { it.copy(current = current, tags = tagRows, mode = ReestimateMode.Review(review)) }
                }
                is EstimateResult.Failure ->
                    _state.update { it.copy(current = current, tags = tagRows, mode = ReestimateMode.Input, error = errorCopy(r.error)) }
            }
        }
    }

    fun editItem(index: Int, item: ReviewItem) = updateReview { list ->
        if (index in list.indices) list.toMutableList().also { it[index] = item } else list
    }

    fun removeItem(index: Int) = updateReview { list ->
        if (index in list.indices) list.toMutableList().also { it.removeAt(index) } else list
    }

    private fun updateReview(f: (List<ReviewItem>) -> List<ReviewItem>) = _state.update {
        val m = it.mode
        if (m is ReestimateMode.Review) it.copy(mode = ReestimateMode.Review(f(m.items)), error = null) else it
    }

    /** Replaces the folder's foods as they are at this moment. If the folder is gone, nothing changes and the error says so. */
    fun save() {
        val st = _state.value
        val m = st.mode as? ReestimateMode.Review ?: return
        if (!st.canSave || saving) return
        val items = m.items.map { NewEntry(it.name.trim(), it.serving ?: return, it.tagId) }
        saving = true
        val gen = generation
        // Not cancelled by reset: a save that has started is committed.
        viewModelScope.launch {
            try {
                val replaced = days.replaceFolderFoods(folderId, items)
                if (gen == generation) _state.update { if (replaced == null) it.copy(error = FOLDER_GONE) else it.copy(mode = ReestimateMode.Saved(replaced)) }
            } finally {
                saving = false
            }
        }
    }
}
