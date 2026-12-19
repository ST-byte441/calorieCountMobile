package app.caloriecount.ui.day

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.caloriecount.R
import app.caloriecount.domain.DayItem
import app.caloriecount.ui.format.formatCalories
import app.caloriecount.ui.theme.Fill
import app.caloriecount.ui.theme.LocalAppStyle
import app.caloriecount.ui.theme.panel

/**
 * Marks a row as one of an open folder's: a line down its left side, which joins up with the rows above and below, and the
 * content indented past it.
 */
@Composable
internal fun Modifier.insideFolder(): Modifier {
    val color = LocalAppStyle.current.folderLine
    return drawBehind { drawRect(color, topLeft = Offset(11.dp.toPx(), 0f), size = Size(3.dp.toPx(), size.height)) }
        .padding(start = 24.dp)
}

/** A folder's name and total. Its foods are rows of their own, shown below while it's open. */
@Composable
fun FolderRow(
    item: DayItem.Folder,
    open: Boolean,
    onToggle: () -> Unit,
    onRename: () -> Unit,
    onUngroup: () -> Unit,
    onReestimate: () -> Unit,
    /** False without an API key: the menu item shows, disabled, with what to do. */
    canReestimate: Boolean,
    /** Moves the folder up (-1) or down (1) in the list. */
    onMoveBy: (Int) -> Unit,
    /** Goes on the drag handle; see [dragHandle]. */
    handleModifier: Modifier,
    /** True for right-handed owners; only the handle moves, the menu stays at the end. */
    handleOnLeft: Boolean,
    modifier: Modifier = Modifier,
) {
    var menu by remember { mutableStateOf(false) }
    val style = LocalAppStyle.current
    Box(
        modifier.fillMaxWidth().padding(top = 8.dp)
            .panel(MaterialTheme.shapes.medium, Fill(style.folderHeader), tint = style.glass?.folderTint ?: Color.Unspecified),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (handleOnLeft) DragHandle(item.folder.name, handleModifier)
            Row(
                Modifier.weight(1f).clickable(onClick = onToggle)
                    .semantics { stateDescription = if (open) "Open" else "Closed"; customActions = moveActions(onMoveBy) }
                    .heightIn(min = 54.dp).padding(start = if (handleOnLeft) 0.dp else 4.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(painterResource(R.drawable.ic_arrow_drop_down), contentDescription = null, Modifier.rotate(if (open) 0f else -90f))
                Text(
                    item.folder.name, Modifier.weight(1f).padding(horizontal = 4.dp), style = MaterialTheme.typography.titleMedium,
                    maxLines = 2, overflow = TextOverflow.Ellipsis,
                )
                Text("${formatCalories(item.total)} Cal", style = MaterialTheme.typography.titleSmall, maxLines = 1)
            }
            Box {
                IconButton(onClick = { menu = true }, modifier = Modifier.size(48.dp)) {
                    Icon(painterResource(R.drawable.ic_more_vert), contentDescription = "Options for ${item.folder.name}")
                }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(text = { Text("Rename") }, onClick = { menu = false; onRename() })
                    DropdownMenuItem(
                        text = {
                            Column {
                                Text("Re-estimate…")
                                if (!canReestimate) Text("Add an API key in Settings", style = MaterialTheme.typography.bodySmall)
                            }
                        },
                        onClick = { menu = false; onReestimate() }, enabled = canReestimate,
                    )
                    DropdownMenuItem(text = { Text("Ungroup") }, onClick = { menu = false; onUngroup() })
                }
            }
            if (!handleOnLeft) DragHandle(item.folder.name, handleModifier)
        }
    }
}
