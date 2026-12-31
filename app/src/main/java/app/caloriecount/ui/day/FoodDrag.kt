package app.caloriecount.ui.day

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListItemInfo
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.caloriecount.domain.DayItem
import app.caloriecount.domain.DragItem
import app.caloriecount.domain.DropAction
import app.caloriecount.domain.DropTarget
import app.caloriecount.domain.ItemRef
import app.caloriecount.domain.Zone
import app.caloriecount.domain.dropAction
import app.caloriecount.domain.order
import app.caloriecount.ui.common.DraggedCopy
import app.caloriecount.ui.common.HandleDragState
import app.caloriecount.ui.common.insertLine
import app.caloriecount.ui.format.formatCalories

/** A food or folder being dragged over the day's list; [HandleDragState] follows the finger. */
@Stable
class FoodDragState(listState: LazyListState) : HandleDragState<DragItem, DropAction>(listState) {
    private var removeBounds by mutableStateOf(Rect.Zero)

    /** The day's list and the folders shown open; set by the screen. */
    var items: List<DayItem> by mutableStateOf(emptyList())
    var open: Set<Long> by mutableStateOf(emptySet())

    /** What each row key stands for, before the finger's place on the row is known. */
    private val targets: Map<String, DropTarget> by derivedStateOf { rowTargets(items, open) }

    private val target: DropTarget? by derivedStateOf { findTarget() }

    private fun findTarget(): DropTarget? {
        val item = held ?: return null
        // Also below the button, where nothing else could be meant.
        if (item.folderId() != null && position.y >= removeBounds.top) return DropTarget.RemoveArea
        if (!listBounds.contains(position)) return null
        val y = position.y - listBounds.top
        val rows = listState.layoutInfo.visibleItemsInfo
        val row = rows.firstOrNull { y >= it.offset && y < it.offset + it.size } ?: return endOfList(rows.lastOrNull(), y)
        val base = targets[row.key] ?: return null
        val part = (y - row.offset) / row.size
        val zone = when {
            part < 0.25f -> Zone.TOP
            part > 0.75f -> Zone.BOTTOM
            // A folder can't be grouped, so it goes above or below, whichever half is nearer.
            item is DragItem.Folder -> if (part < 0.5f) Zone.TOP else Zone.BOTTOM
            else -> Zone.MIDDLE
        }
        return base.at(zone)
    }

    /** The blank space after the last row means the end of the list, once scrolling has brought the finger there. */
    private fun endOfList(last: LazyListItemInfo?, y: Float): DropTarget? {
        if (last == null || !listState.canScrollBackward) return null
        if (last.index != listState.layoutInfo.totalItemsCount - 1 || y < last.offset + last.size) return null
        return targets[last.key]?.at(Zone.BOTTOM)
    }

    /** What letting go now would do. */
    override val action: DropAction by derivedStateOf {
        val item = held
        if (item == null || !moved) DropAction.None else dropAction(item, target, items)
    }

    // Scrolling the list wouldn't help an item held over the button.
    override val canScroll: Boolean get() = target != DropTarget.RemoveArea

    /** The row key and edge where the line showing an insert goes; null when letting go would not insert. */
    val insertLine: Pair<String, Zone>? by derivedStateOf { (action as? DropAction.Insert)?.let { lineFor(it) } }

    private fun lineFor(insert: DropAction.Insert): Pair<String, Zone>? {
        val order = items.order()
        val folderId = insert.dest.folderId
        if (folderId != null) {
            val rest = order.inFolders[folderId].orEmpty().filter { ItemRef.Food(it) != insert.ref }
            return (rest.getOrNull(insert.dest.index)?.let { foodKey(it) } ?: addKey(folderId)) to Zone.TOP
        }
        val rest = order.top.filter { it != insert.ref }
        rest.getOrNull(insert.dest.index)?.let { return keyOf(it) to Zone.TOP }
        return when (val last = rest.lastOrNull()) {
            null -> null
            is ItemRef.Folder -> (if (last.id in open) addKey(last.id) else folderKey(last.id)) to Zone.BOTTOM
            is ItemRef.Food -> foodKey(last.id) to Zone.BOTTOM
        }
    }

    /** True once a food from a folder is really on the move, so it may be headed for the remove area. */
    val removing: Boolean by derivedStateOf { moved && held?.folderId() != null }

    fun onRemoveArea(c: LayoutCoordinates) { boundsOf(c)?.let { removeBounds = it } }
}

/** The line showing an insert, when it goes on the row with [key]. */
@Composable
fun Modifier.insertLine(state: FoodDragState, key: String): Modifier = insertLine(state.insertLine?.takeIf { it.first == key }?.second)

private fun DragItem.folderId(): Long? = (this as? DragItem.Food)?.entry?.folderId

private fun keyOf(ref: ItemRef) = when (ref) {
    is ItemRef.Food -> foodKey(ref.id)
    is ItemRef.Folder -> folderKey(ref.id)
}

private fun DropTarget.at(zone: Zone): DropTarget = when (this) {
    is DropTarget.OnFood -> copy(zone = zone)
    is DropTarget.OnFolder -> copy(zone = zone)
    is DropTarget.OnAddRow -> copy(zone = zone)
    DropTarget.RemoveArea -> this
}

/** What each row of the shown list stands for. Only open folders show their foods and "+ Add food". */
private fun rowTargets(items: List<DayItem>, open: Set<Long>): Map<String, DropTarget> = buildMap {
    items.forEach { item ->
        when (item) {
            is DayItem.Food -> put(foodKey(item.entry.id), DropTarget.OnFood(item.entry, Zone.MIDDLE))
            is DayItem.Folder -> {
                val id = item.folder.id
                put(folderKey(id), DropTarget.OnFolder(id, id in open, Zone.MIDDLE))
                if (id in open) {
                    item.entries.forEach { put(foodKey(it.id), DropTarget.OnFood(it, Zone.MIDDLE)) }
                    put(addKey(id), DropTarget.OnAddRow(id, Zone.MIDDLE))
                }
            }
        }
    }
}

/** The copy of the food or folder that follows the finger. */
@Composable
fun DraggedFood(state: FoodDragState) {
    val (name, calories) = when (val item = state.dragged ?: return) {
        is DragItem.Food -> item.entry.name to item.entry.calories
        is DragItem.Folder -> state.items.filterIsInstance<DayItem.Folder>().firstOrNull { it.folder.id == item.folderId }
            ?.let { it.folder.name to it.total } ?: return
    }
    DraggedCopy(state) {
        Text(name, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text("${formatCalories(calories)} Cal", Modifier.padding(start = 12.dp))
    }
}
