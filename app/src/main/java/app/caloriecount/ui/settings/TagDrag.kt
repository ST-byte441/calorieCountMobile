package app.caloriecount.ui.settings

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import app.caloriecount.domain.TagDrag
import app.caloriecount.domain.TagDrop
import app.caloriecount.domain.TagRow
import app.caloriecount.domain.tagDrop
import app.caloriecount.ui.common.DraggedCopy
import app.caloriecount.ui.common.HandleDragState
import app.caloriecount.ui.common.insertLine

/** A tag or group being dragged on the Tags screen. Where it may go is up to [tagDrop]. */
@Stable
class TagDragState(listState: LazyListState) : HandleDragState<TagDrag, TagDrop?>(listState) {
    /** The lines shown; set by the screen. */
    var rows: List<TagRow> by mutableStateOf(emptyList())

    override val action: TagDrop? by derivedStateOf { if (moved) held?.let(::dropFor) else null }

    private fun dropFor(item: TagDrag): TagDrop? {
        if (!listBounds.contains(position)) return null
        val y = position.y - listBounds.top
        val shown = listState.layoutInfo.visibleItemsInfo
        // The blank space after the last row counts as its lower half.
        val row = shown.firstOrNull { y < it.offset + it.size } ?: shown.lastOrNull() ?: return null
        return tagDrop(item, rows, row.key as String, lowerHalf = y >= row.offset + row.size / 2f)
    }
}

/** The line showing where the dragged item will go, when it goes on the row with [key]. */
@Composable
internal fun Modifier.insertLine(state: TagDragState, key: String): Modifier = insertLine(state.action?.takeIf { it.lineKey == key }?.lineZone)

/** The copy of the tag or group that follows the finger. */
@Composable
internal fun DraggedTag(state: TagDragState) {
    val text = when (val item = state.dragged ?: return) {
        is TagDrag.Tag -> state.rows.firstNotNullOfOrNull { r -> (r as? TagRow.Tag)?.tag?.takeIf { it.id == item.id } }?.let { "${it.emoji} ${it.name}" }
        is TagDrag.Group -> state.rows.firstNotNullOfOrNull { r -> (r as? TagRow.Heading)?.section?.group?.takeIf { it.id == item.id } }?.name
    } ?: return
    DraggedCopy(state, Modifier.fillMaxWidth(0.6f).wrapContentWidth(Alignment.Start)) { Text(text, maxLines = 1, overflow = TextOverflow.Ellipsis) }
}
