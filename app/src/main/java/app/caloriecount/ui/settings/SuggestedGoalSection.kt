package app.caloriecount.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.caloriecount.data.BodyState
import app.caloriecount.domain.GoalReason
import app.caloriecount.ui.common.AccentOutlinedButton
import app.caloriecount.ui.format.formatCalories

/** Offers a daily goal next to the typed one. The goal changes only when [onUse] is tapped. [state] is null until read. */
@Composable
fun SuggestedGoalSection(state: BodyState?, goal: Int, onUse: () -> Unit, onOpenDetails: () -> Unit) {
    if (state == null) {
        // As tall as the button, so the settings below don't jump when it appears.
        Spacer(Modifier.height(48.dp))
        return
    }
    val details = state.details
    if (details == null) {
        AccentOutlinedButton("Suggest a goal", onClick = onOpenDetails)
        return
    }
    val suggestion = state.numbers?.suggestion
    val calories = suggestion?.calories
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        when {
            state.weightLb == null -> Text("Log your weight to get a suggestion.")
            suggestion == null -> Text(AGE_LIMIT_TEXT)
            calories != null && calories == goal -> Text("Your goal matches the suggestion.")
            else -> {
                if (calories != null) {
                    val why = if (suggestion.reason == GoalReason.PACE) " to lose ${details.pace.label} lb a week" else ""
                    Text("Suggested: ${formatCalories(calories)}$why")
                }
                reasonText(suggestion.reason, details)?.let { Text(it) }
            }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (calories != null && calories != goal) UseGoalButton(calories, goal, onUse)
            AccentOutlinedButton("Change details", onClick = onOpenDetails)
        }
    }
}
