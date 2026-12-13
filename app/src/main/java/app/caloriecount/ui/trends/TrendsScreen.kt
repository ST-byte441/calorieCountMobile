package app.caloriecount.ui.trends

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.IconButton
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
import app.caloriecount.domain.TrendRange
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
            IconButton(onClick = vm::previous) { Text("‹", style = MaterialTheme.typography.headlineSmall) }
            Text(s.label, style = MaterialTheme.typography.titleMedium)
            IconButton(onClick = vm::next, enabled = s.canGoForward) { Text("›", style = MaterialTheme.typography.headlineSmall) }
        }
        Text("Calories", style = MaterialTheme.typography.titleSmall)
        CalorieChart(s.bars, onDayClick = onOpenDay)
        Text("Weight", style = MaterialTheme.typography.titleSmall)
        WeightChart(s.weights, s.goalWeightLb, s.period)
        Text(s.summary, style = MaterialTheme.typography.bodyMedium)
    }
}
