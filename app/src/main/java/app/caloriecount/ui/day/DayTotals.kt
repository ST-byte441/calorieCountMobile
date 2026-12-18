package app.caloriecount.ui.day

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.caloriecount.domain.DayState
import app.caloriecount.ui.format.formatCalories
import app.caloriecount.ui.theme.LocalAppStyle

/** The day's total against its goal, and what to do with a day that has no foods. */
@Composable
internal fun DayTotals(state: DayUiState, onMarkFast: () -> Unit, onUndoFast: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val accent = if (state.isOver) colors.error else colors.primary
    Column(Modifier.fillMaxWidth()) {
        Text(
            if (state.state == DayState.FAST) "Fast day · 0 Cal" else "${formatCalories(state.total)} Cal",
            style = MaterialTheme.typography.headlineMedium, color = if (state.isOver) colors.error else colors.onSurface,
        )
        Text("Goal: ${formatCalories(state.goal)}", Modifier.padding(top = 4.dp, bottom = 10.dp), style = MaterialTheme.typography.bodyLarge)
        LinearProgressIndicator(
            progress = { if (state.goal <= 0) 0f else (state.total.toFloat() / state.goal).coerceIn(0f, 1f) },
            modifier = Modifier.fillMaxWidth().height(9.dp), color = accent, trackColor = LocalAppStyle.current.progressTrack,
            strokeCap = StrokeCap.Round, gapSize = 0.dp, drawStopIndicator = {},
        )
        if (state.state != DayState.FAST) {
            Text(
                state.remaining, Modifier.padding(top = 8.dp), color = accent,
                style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium,
            )
        }
        when (state.state) {
            // Quiet on purpose: it's only for a day marked by mistake.
            DayState.FAST -> TextButton(onClick = onUndoFast, contentPadding = PaddingValues(vertical = 8.dp)) { Text("Undo fast") }
            DayState.LOGGED -> HorizontalDivider(Modifier.padding(top = 16.dp))
            else -> Column(Modifier.padding(top = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(if (state.isToday) "Nothing logged yet" else "Nothing logged for this day")
                if (state.state != DayState.FUTURE) OutlinedButton(onClick = onMarkFast) { Text("Mark as fast day") }
            }
        }
    }
}
