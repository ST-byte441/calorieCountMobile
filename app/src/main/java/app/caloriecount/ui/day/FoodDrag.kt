package app.caloriecount.ui.day

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListItemInfo
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import app.caloriecount.domain.DayItem
import app.caloriecount.domain.DragItem
import app.caloriecount.domain.DropAction
import app.caloriecount.domain.DropTarget
import app.caloriecount.domain.ItemRef
import app.caloriecount.domain.Zone
import app.caloriecount.domain.dropAction
import app.caloriecount.domain.order
import app.caloriecount.ui.format.formatCalories
import kotlinx.coroutines.flow.collectLatest
import kotlin.math.roundToInt

/**
 * A food or folder being dragged over the day's list. Its handle starts the drag with [start] ([dragHandle]), but the
 * pointer is followed on the container around the list ([trackPointer]), because the row itself can scroll out of the
 * list during the drag. All positions are in the container.
 */
@Stable
class FoodDragState(val listState: LazyListState) {
    /** Set as soon as a handle is touched; it only counts as a drag once the finger moves. */
    private var held by mutableStateOf<DragItem?>(null)
    var position by mutableStateOf(Offset.Zero)
        private set
    /** False until the finger really moves, so a touch alone never scrolls, drops or shows anything. */
    private var moved by mutableStateOf(false)
    private var startedAt = Offset.Zero
    private var fingerDown = false

    private var container: LayoutCoordinates? = null
    private var listBounds by mutableStateOf(Rect.Zero)
    private var removeBounds by mutableStateOf(Rect.Zero)

    /** The day's list and the folders shown open; set by the screen. */
    var items: List<DayItem> by mutableStateOf(emptyList())
    var open: Set<Long> by mutableStateOf(emptySet())

    /** What each row key stands for, before the finger's place on the row is known. */
    private val targets: Map<String, DropTarget> by derivedStateOf { rowTargets(items, open) }

    /** The item on the move, once the finger has moved. */
    val dragged: DragItem? by derivedStateOf { held.takeIf { moved } }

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
    val action: DropAction by derivedStateOf {
        val item = held
        if (item == null || !moved) DropAction.None else dropAction(item, target, items)
    }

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

    fun onContainer(c: LayoutCoordinates) { container = c }
    fun onList(c: LayoutCoordinates) { boundsOf(c)?.let { listBounds = it } }
    fun onRemoveArea(c: LayoutCoordinates) { boundsOf(c)?.let { removeBounds = it } }
    private fun boundsOf(c: LayoutCoordinates): Rect? = container?.takeIf { it.isAttached }?.localBoundingBoxOf(c)

    /** False when no finger is down, as when a screen reader activates the handle. */
    fun start(item: DragItem): Boolean {
        if (!fingerDown || held != null) return false
        startedAt = position
        moved = false
        held = item
        return true
    }

    private fun end() { held = null; moved = false }

    /** Follows one finger. While dragging it takes every event first, so the list doesn't scroll and no row is tapped. */
    suspend fun PointerInputScope.trackPointer(onDrop: (DropAction) -> Unit) = awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        position = down.position
        fingerDown = true
        try {
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                val finger = event.changes.firstOrNull { it.id == down.id } ?: break
                // The system cancels a gesture by sending a release that is already consumed.
                val cancelled = finger.isConsumed || event.changes.count { it.pressed } > 1
                if (finger.pressed) position = finger.position
                if (held != null) {
                    if ((position - startedAt).getDistance() > viewConfiguration.touchSlop) moved = true
                    event.changes.forEach { it.consume() }
                    if (cancelled) end()
                    if (!finger.pressed && !cancelled) {
                        val result = action
                        end()
                        onDrop(result)
                    }
                }
                if (!finger.pressed) break
            }
        } finally {
            fingerDown = false
            end()
        }
    }

    /** -1 or 1 while a dragged item is held near the top or bottom of the list, else 0. */
    fun edge(maxZone: Float): Int {
        val zone = minOf(maxZone, listBounds.height / 4) // leaves a still middle on short screens
        return when {
            held == null || !moved || target == DropTarget.RemoveArea -> 0
            position.y < listBounds.top + zone -> -1
            position.y > listBounds.bottom - zone -> 1
            else -> 0
        }
    }
}

/** A row's drag handle: touching it picks up [item] at once, and the drag begins when the finger moves past the touch slop. */
fun Modifier.dragHandle(state: FoodDragState, item: DragItem): Modifier = pointerInput(state, item) {
    awaitEachGesture {
        val down = awaitFirstDown()
        // Taken, so the row under the handle isn't pressed too.
        if (state.start(item)) down.consume()
    }
}

/** A 2.dp line on the top or bottom edge of the row with [key], where an insert would put the dragged item. */
@Composable
fun Modifier.insertLine(state: FoodDragState, key: String): Modifier {
    val edge = state.insertLine?.takeIf { it.first == key }?.second ?: return this
    val color = MaterialTheme.colorScheme.primary
    return drawWithContent {
        drawContent()
        val height = 2.dp.toPx()
        val top = if (edge == Zone.TOP) 0f else size.height - height
        drawRect(color, topLeft = Offset(0f, top), size = Size(size.width, height))
    }
}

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

/** Scrolls the list while an item is held near its top or bottom edge. */
@Composable
fun DragAutoScroll(state: FoodDragState) {
    val density = LocalDensity.current
    LaunchedEffect(state, density) {
        val zone = with(density) { 64.dp.toPx() }
        val speed = with(density) { 480.dp.toPx() } // per second
        snapshotFlow { state.edge(zone) }.collectLatest { direction ->
            if (direction == 0) return@collectLatest
            var last = withFrameNanos { it }
            while (if (direction > 0) state.listState.canScrollForward else state.listState.canScrollBackward) {
                val now = withFrameNanos { it }
                state.listState.scrollBy(direction * speed * (now - last) / 1_000_000_000f)
                last = now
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
    val lift = with(LocalDensity.current) { 56.dp.toPx() }
    Surface(
        Modifier.offset { IntOffset(0, (state.position.y - lift).roundToInt()) }.fillMaxWidth().clearAndSetSemantics {},
        shape = MaterialTheme.shapes.medium, shadowElevation = 8.dp, color = MaterialTheme.colorScheme.primaryContainer,
    ) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            Text(name, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("${formatCalories(calories)} Cal", Modifier.padding(start = 12.dp))
        }
    }
}
