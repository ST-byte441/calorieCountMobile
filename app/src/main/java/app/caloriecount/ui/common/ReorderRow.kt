package app.caloriecount.ui.common

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.caloriecount.R
import app.caloriecount.domain.Zone
import app.caloriecount.ui.theme.LocalAppStyle

/** A 2.dp line on the top or bottom [edge] of a row, where letting go would put the dragged item; none when null. */
@Composable
fun Modifier.insertLine(edge: Zone?): Modifier {
    if (edge == null) return this
    val color = MaterialTheme.colorScheme.primary
    return drawWithContent {
        drawContent()
        val height = 2.dp.toPx()
        val top = if (edge == Zone.TOP) 0f else size.height - height
        drawRect(color, topLeft = Offset(0f, top), size = Size(size.width, height))
    }
}

/**
 * Marks a row as one of an open folder's: a line down its left side, which joins up with the rows above and below, and the
 * content indented past it.
 */
@Composable
fun Modifier.insideFolder(): Modifier {
    val color = LocalAppStyle.current.folderLine
    return drawBehind { drawRect(color, topLeft = Offset(11.dp.toPx(), 0f), size = Size(3.dp.toPx(), size.height)) }
        .padding(start = 24.dp)
}

/** "Move up" and "Move down", for screen readers in place of dragging. */
fun moveActions(onMoveBy: (Int) -> Unit) = listOf(
    CustomAccessibilityAction("Move up") { onMoveBy(-1); true },
    CustomAccessibilityAction("Move down") { onMoveBy(1); true },
)

/** The ⠿ at the start or end of a row. A node of its own, so it can be found and labelled apart from the row. */
@Composable
fun ReorderHandle(description: String, handleModifier: Modifier) {
    Icon(
        painterResource(R.drawable.ic_drag_handle), contentDescription = description,
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = handleModifier.semantics(mergeDescendants = true) {}.size(48.dp).padding(12.dp),
    )
}
