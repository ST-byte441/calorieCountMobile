package app.caloriecount.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.caloriecount.data.GoalRepository
import app.caloriecount.data.WeightRepository
import app.caloriecount.domain.AGE_RANGE
import app.caloriecount.domain.ActivityLevel
import app.caloriecount.domain.BodyDetails
import app.caloriecount.domain.BodyNumbers
import app.caloriecount.domain.HEIGHT_RANGE_IN
import app.caloriecount.domain.Pace
import app.caloriecount.domain.Sex
import app.caloriecount.domain.Today
import app.caloriecount.domain.ageOn
import app.caloriecount.domain.bodyNumbers
import app.caloriecount.settings.SettingsStore
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate

data class GoalDetailsUiState(
    val feet: String,
    val inches: String,
    val birthday: LocalDate?,
    val age: Int?,
    val sex: Sex?,
    val activity: ActivityLevel?,
    val pace: Pace,
    val heightError: String?,
    val birthdayError: String?,
    /** What's filled in, or null until all of it is valid. */
    val details: BodyDetails?,
    val weightLb: Double?,
    val numbers: BodyNumbers?,
    val currentGoal: Int,
)

/** Saves the details whenever all of them are valid. The goal changes only through [useSuggestion]. */
class GoalDetailsViewModel(
    private val settings: SettingsStore,
    weights: WeightRepository,
    private val goals: GoalRepository,
    private val today: Today,
) : ViewModel() {
    /** The fields as typed, which can be blank or wrong. */
    private data class Fields(
        val feet: String = "",
        val inches: String = "",
        val birthday: LocalDate? = null,
        val sex: Sex? = null,
        val activity: ActivityLevel? = null,
        val pace: Pace = Pace.ONE,
    ) {
        val hasHeight get() = feet.isNotBlank() && inches.isNotBlank()

        /** Null when blank or out of range. */
        val heightIn: Int?
            get() {
                val ft = feet.trim().toIntOrNull()?.takeIf { it in 0..9 } ?: return null
                val inch = inches.trim().toIntOrNull()?.takeIf { it in 0..11 } ?: return null
                return (ft * 12 + inch).takeIf { it in HEIGHT_RANGE_IN }
            }

        fun details(today: LocalDate): BodyDetails? {
            return BodyDetails(
                heightIn = heightIn ?: return null,
                birthday = birthday?.takeIf { ageOn(it, today) in AGE_RANGE } ?: return null,
                sex = sex ?: return null,
                activity = activity ?: return null,
                pace = pace,
            )
        }
    }

    /** Null until the saved details have been read. */
    private val fields = MutableStateFlow<Fields?>(null)
    private val date = MutableStateFlow(today.date())

    init {
        viewModelScope.launch {
            val saved = settings.settings.first().bodyDetails
            fields.value = if (saved == null) Fields() else Fields(
                (saved.heightIn / 12).toString(), (saved.heightIn % 12).toString(),
                saved.birthday, saved.sex, saved.activity, saved.pace,
            )
        }
    }

    val state: StateFlow<GoalDetailsUiState?> = combine(
        fields, settings.settings, weights.observeFirstAndLast(), goals.observeCurrentGoal(), date,
    ) { f, saved, (_, latest), goal, day ->
        if (f == null) return@combine null
        val age = f.birthday?.let { ageOn(it, day) }
        val details = f.details(day)
        GoalDetailsUiState(
            f.feet, f.inches, f.birthday, age, f.sex, f.activity, f.pace,
            heightError = if (f.hasHeight && f.heightIn == null) "Enter a height from 4 ft 0 in to 7 ft 11 in." else null,
            birthdayError = if (age != null && age !in AGE_RANGE) AGE_LIMIT_TEXT else null,
            details = details,
            weightLb = latest?.weightLb,
            numbers = if (details == null || latest == null) null else bodyNumbers(details, latest.weightLb, saved.goalWeightLb, day),
            currentGoal = goal,
        )
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    fun setFeet(s: String) = edit { it.copy(feet = s) }
    fun setInches(s: String) = edit { it.copy(inches = s) }
    fun setBirthday(d: LocalDate) = edit { it.copy(birthday = d) }
    fun setSex(s: Sex) = edit { it.copy(sex = s) }
    fun setActivity(a: ActivityLevel) = edit { it.copy(activity = a) }
    fun setPace(p: Pace) = edit { it.copy(pace = p) }

    private fun edit(change: (Fields) -> Fields) {
        val changed = change(fields.value ?: return)
        fields.value = changed
        val details = changed.details(date.value) ?: return
        // Finished even when the screen is closed right after the last edit.
        viewModelScope.launch { withContext(NonCancellable) { settings.setBodyDetails(details) } }
    }

    fun useSuggestion() {
        val calories = state.value?.numbers?.suggestion?.calories ?: return
        viewModelScope.launch { goals.setGoal(calories) }
    }

    /** The app can stay open past midnight, and into a birthday. */
    fun onResume() { date.value = today.date() }
}
