package app.caloriecount.data

import app.caloriecount.domain.BodyDetails
import app.caloriecount.domain.BodyNumbers
import app.caloriecount.domain.bodyNumbers
import app.caloriecount.settings.SettingsStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import java.time.LocalDate

/** [numbers] is null without details or a weigh-in, or outside the age range. */
data class BodyState(val details: BodyDetails?, val weightLb: Double?, val numbers: BodyNumbers?)

/** Works out the suggested goal from the saved details and the latest weigh-in. It never changes the goal itself. */
class BodyRepository(private val settings: SettingsStore, private val weights: WeightRepository) {
    fun observe(today: Flow<LocalDate>): Flow<BodyState> =
        combine(settings.settings, weights.observeFirstAndLast(), today) { s, (_, latest), date ->
            val details = s.bodyDetails
            val weight = latest?.weightLb
            val numbers = if (details != null && weight != null) bodyNumbers(details, weight, s.goalWeightLb, date) else null
            BodyState(details, weight, numbers)
        }.distinctUntilChanged()
}
