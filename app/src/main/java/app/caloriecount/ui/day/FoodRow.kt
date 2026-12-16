package app.caloriecount.ui.day

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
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
    /** The emoji of the food's tag, if it has one. */
    tagEmoji: String?,
    onEdit: () -> Unit,
    onChangeAmount: (Int) -> Unit,
    onDelete: () -> Unit,
    onMove: () -> Unit,
    /** Moves the food up (-1) or down (1) in its own list. */
    onMoveBy: (Int) -> Unit,
    /** Goes on the drag handle; see [dragHandle]. */
    handleModifier: Modifier,
    /** True for right-handed owners, so a thumb on the right edge doesn't pick the food up. */
    handleOnLeft: Boolean,
    modifier: Modifier = Modifier,
) {
    ListItem(
        modifier = modifier
            .clickable(onClick = onEdit)
            .semantics { customActions = listOf(CustomAccessibilityAction("Move to folder") { onMove(); true }) + moveActions(onMoveBy) },
        headlineContent = {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(if (tagEmoji != null) "$tagEmoji ${entry.name}" else entry.name, Modifier.weight(1f))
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
        leadingContent = if (handleOnLeft) { { DragHandle(entry.name, handleModifier) } } else null,
        trailingContent = if (handleOnLeft) null else { { DragHandle(entry.name, handleModifier) } },
    )
}

/** "Move up" and "Move down", for screen readers in place of dragging. */
internal fun moveActions(onMoveBy: (Int) -> Unit) = listOf(
    CustomAccessibilityAction("Move up") { onMoveBy(-1); true },
    CustomAccessibilityAction("Move down") { onMoveBy(1); true },
)

/** The ⠿ at the start or end of a row. A node of its own, so it can be found and labelled apart from the row. */
@Composable
internal fun DragHandle(name: String, handleModifier: Modifier) {
    Icon(
        painterResource(R.drawable.ic_drag_handle), contentDescription = "Reorder or group $name",
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = handleModifier.semantics(mergeDescendants = true) {}.size(48.dp).padding(12.dp),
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
