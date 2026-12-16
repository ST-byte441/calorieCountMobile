package app.caloriecount.ui.trends

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.material3.Surface
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.caloriecount.R
import app.caloriecount.domain.TrendRange
import app.caloriecount.ui.common.ArrowButton
import java.time.LocalDate

@Composable
fun TrendsScreen(vm: TrendsViewModel, onOpenDay: (LocalDate) -> Unit) {
    val s by vm.state.collectAsStateWithLifecycle()
    val ranges = listOf(TrendRange.WEEK to "Week", TrendRange.MONTH to "Month", TrendRange.THREE_MONTHS to "3M")
    Column(
        Modifier.verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            ranges.forEachIndexed { i, (r, label) ->
                SegmentedButton(
                    selected = s.range == r,
                    onClick = { vm.setRange(r) },
                    shape = SegmentedButtonDefaults.itemShape(i, ranges.size),
                ) { Text(label) }
            }
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            ArrowButton(R.drawable.ic_chevron_left, "Previous period", vm::previous)
            Text(s.label, style = MaterialTheme.typography.titleMedium)
            ArrowButton(R.drawable.ic_chevron_right, "Next period", vm::next, enabled = s.canGoForward)
        }
        Text("Calories", style = MaterialTheme.typography.titleSmall)
        CalorieChart(s.bars, onDayClick = onOpenDay)
        StatRow(s.tiles)
        s.counts?.let { SubtleLine(it) }
        Text("Weight", style = MaterialTheme.typography.titleSmall)
        WeightChart(s.weights, s.goalWeightLb, s.period)
        if (s.weightTiles.isNotEmpty()) StatRow(s.weightTiles)
        s.weightRate?.let { SubtleLine(it) }
    }
}

/** Stat tiles sharing one row equally; at most three, so they never wrap. */
@Composable
private fun StatRow(tiles: List<StatTile>) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        tiles.forEach { t ->
            Surface(Modifier.weight(1f), shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                    Text(t.value, style = MaterialTheme.typography.titleMedium)
                    Text(t.label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun SubtleLine(text: String) {
    Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}
