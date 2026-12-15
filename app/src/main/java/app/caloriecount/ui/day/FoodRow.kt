package app.caloriecount.ui.day

import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.caloriecount.R
import app.caloriecount.data.db.FoodEntry
import app.caloriecount.data.db.serving
import app.caloriecount.domain.formatAmount
import app.caloriecount.ui.common.ArrowButton
import app.caloriecount.ui.format.formatCalories

@Composable
fun FoodRow(
    entry: FoodEntry,
    onEdit: () -> Unit,
    onChangeAmount: (Int) -> Unit,
    onDelete: () -> Unit,
    onMove: () -> Unit,
    /** Starts dragging this food; false when there is no finger to follow. */
    onDragStart: () -> Boolean,
    modifier: Modifier = Modifier,
) {
    ListItem(
        modifier = modifier
            .combinedClickable(onLongClickLabel = "Move to folder", onLongClick = { if (!onDragStart()) onMove() }, onClick = onEdit)
            .semantics { customActions = listOf(CustomAccessibilityAction("Move to folder") { onMove(); true }) },
        headlineContent = {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(entry.name, Modifier.weight(1f))
                Text("${formatCalories(entry.calories)} Cal", style = MaterialTheme.typography.bodyMedium)
            }
        },
        // A second line of its own, so the buttons fit next to long names on narrow screens.
        supportingContent = {
            Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                AmountStepper(entry, onChangeAmount)
                Spacer(Modifier.weight(1f))
                TextButton(onClick = onDelete) { Text("Delete") }
            }
        },
    )
}

@Composable
private fun AmountStepper(entry: FoodEntry, onChange: (Int) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        ArrowButton(
            R.drawable.ic_remove, "One less ${entry.name}", { onChange(-1) }, enabled = entry.serving.step(-1) != null,
        )
        Text(
            formatAmount(entry.amount), style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurface, maxLines = 1, modifier = Modifier.widthIn(min = 40.dp).padding(horizontal = 4.dp),
        )
        ArrowButton(
            R.drawable.ic_add, "One more ${entry.name}", { onChange(1) }, enabled = entry.serving.step(1) != null,
        )
    }
}
