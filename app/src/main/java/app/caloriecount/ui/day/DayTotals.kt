package app.caloriecount.ui.day

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.caloriecount.domain.DayState
import app.caloriecount.ui.format.formatCalories
import app.caloriecount.ui.theme.LocalAppStyle
import app.caloriecount.ui.theme.TotalsStyle

/** The day's total against its goal, and what to do with a day that has no foods. */
@Composable
internal fun DayTotals(state: DayUiState, onMarkFast: () -> Unit, onUndoFast: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val totals = LocalAppStyle.current.totals
    Column(Modifier.fillMaxWidth()) {
        when (totals) {
            TotalsStyle.Plain -> Totals(
                state, number = if (state.isOver) colors.error else colors.onSurface, goal = colors.onSurface,
                bar = if (state.isOver) colors.error else colors.primary, track = LocalAppStyle.current.progressTrack,
            )
            is TotalsStyle.Card -> Totals(
                state, number = if (state.isOver) totals.over else totals.content, goal = totals.content,
                bar = if (state.isOver) totals.over else totals.bar, track = totals.track,
                // A remaining line in the bar's color could be hard to read on the card.
                remaining = if (state.isOver) totals.over else totals.content,
                modifier = Modifier.background(totals.fill, MaterialTheme.shapes.large).padding(16.dp),
            )
        }
        when (state.state) {
            // Quiet on purpose: it's only for a day marked by mistake.
            DayState.FAST -> TextButton(onClick = onUndoFast, contentPadding = PaddingValues(vertical = 8.dp)) { Text("Undo fast") }
            DayState.LOGGED -> when (totals) {
                TotalsStyle.Plain -> HorizontalDivider(Modifier.padding(top = 16.dp))
                is TotalsStyle.Card -> Unit
            }
            else -> Column(Modifier.padding(top = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(if (state.isToday) "Nothing logged yet" else "Nothing logged for this day")
                if (state.state != DayState.FUTURE) {
                    OutlinedButton(
                        onClick = onMarkFast, colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.primary),
                        border = BorderStroke(1.3.dp, colors.outline),
                    ) { Text("Mark as fast day") }
                }
            }
        }
    }
}

@Composable
private fun Totals(
    state: DayUiState, number: Color, goal: Color, bar: Color, track: Color, modifier: Modifier = Modifier, remaining: Color = bar,
) {
    Column(modifier.fillMaxWidth()) {
        Text(
            if (state.state == DayState.FAST) "Fast day · 0 Cal" else "${formatCalories(state.total)} Cal",
            style = MaterialTheme.typography.headlineMedium, color = number,
        )
        Text(
            "Goal: ${formatCalories(state.goal)}", Modifier.padding(top = 4.dp, bottom = 10.dp),
            style = MaterialTheme.typography.bodyLarge, color = goal,
        )
        LinearProgressIndicator(
            progress = { if (state.goal <= 0) 0f else (state.total.toFloat() / state.goal).coerceIn(0f, 1f) },
            modifier = Modifier.fillMaxWidth().height(9.dp), color = bar, trackColor = track,
            strokeCap = StrokeCap.Round, gapSize = 0.dp, drawStopIndicator = {},
        )
        if (state.state != DayState.FAST) {
            Text(
                state.remaining, Modifier.padding(top = 8.dp), color = remaining,
                style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium,
            )
        }
    }
}
