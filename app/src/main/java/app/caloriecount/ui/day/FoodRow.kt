package app.caloriecount.ui.day

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.caloriecount.R
import app.caloriecount.data.db.FoodEntry
import app.caloriecount.ui.format.formatCalories
import app.caloriecount.ui.theme.Fill
import app.caloriecount.ui.theme.LocalAppStyle
import app.caloriecount.ui.theme.RowAction
import app.caloriecount.ui.theme.RowStyle
import app.caloriecount.ui.theme.panel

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
    val rows = LocalAppStyle.current.rows
    val surface = when (rows) {
        RowStyle.Divided -> Modifier
        is RowStyle.Cards -> Modifier.padding(bottom = 6.dp).panel(MaterialTheme.shapes.medium, Fill(rows.fill)).padding(end = if (handleOnLeft) 10.dp else 0.dp)
    }
    Column(
        modifier.fillMaxWidth().then(surface).clickable(onClick = onEdit)
            .semantics { customActions = listOf(CustomAccessibilityAction("Move to folder") { onMove(); true }) + moveActions(onMoveBy) },
    ) {
        Row(Modifier.padding(top = 10.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            if (handleOnLeft) DragHandle(entry.name, handleModifier)
            // The amount gets a line of its own, so it fits under long names on narrow screens.
            Row(Modifier.weight(1f)) {
                if (tagEmoji != null) Text(tagEmoji, Modifier.padding(end = 8.dp), style = MaterialTheme.typography.bodyLarge)
                Column(Modifier.weight(1f)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(entry.name, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                        Text("${formatCalories(entry.calories)} Cal", style = MaterialTheme.typography.bodyMedium, maxLines = 1)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        // Takes what the trash icon leaves, so a long amount never squeezes the icon.
                        Box(Modifier.weight(1f)) { AmountControl(entry, onChangeAmount) }
                        when (LocalAppStyle.current.rowAction) {
                            RowAction.TRASH -> IconButton(onClick = onDelete, modifier = Modifier.size(48.dp)) {
                                // At the end of its touch area, so it lines up with the calories above.
                                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.CenterEnd) {
                                    Icon(painterResource(R.drawable.ic_delete), contentDescription = "Delete ${entry.name}", Modifier.size(22.dp))
                                }
                            }
                            RowAction.MENU -> FoodMenu(entry.name, onEdit, onMove, onDelete)
                        }
                    }
                }
            }
            if (!handleOnLeft) DragHandle(entry.name, handleModifier)
        }
        when (rows) {
            RowStyle.Divided -> HorizontalDivider()
            is RowStyle.Cards -> Unit
        }
    }
}

@Composable
private fun FoodMenu(name: String, onEdit: () -> Unit, onMove: () -> Unit, onDelete: () -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }, modifier = Modifier.size(48.dp)) {
            Icon(painterResource(R.drawable.ic_more_vert), contentDescription = "Options for $name")
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            listOf("Edit" to onEdit, "Move to folder" to onMove, "Delete" to onDelete).forEach { (label, action) ->
                DropdownMenuItem(text = { Text(label) }, onClick = { open = false; action() })
            }
        }
    }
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
