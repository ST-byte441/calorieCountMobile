package app.caloriecount.ui.day

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import app.caloriecount.data.db.FoodEntry
import app.caloriecount.domain.DragItem
import app.caloriecount.domain.DropAction
import app.caloriecount.domain.DropTarget
import app.caloriecount.domain.dropAction
import app.caloriecount.ui.format.formatCalories
import kotlinx.coroutines.flow.collectLatest
import kotlin.math.roundToInt

/**
 * A food being dragged over the day's list. A row starts the drag with [start], but the pointer is followed on the
 * container around the list ([trackPointer]), because the row itself can scroll out of the list during the drag.
 * All positions are in the container.
 */
@Stable
class FoodDragState(val listState: LazyListState) {
    var dragged by mutableStateOf<FoodEntry?>(null)
        private set
    var position by mutableStateOf(Offset.Zero)
        private set
    /** False until the finger really moves, so a long press alone never scrolls or drops. */
    private var moved by mutableStateOf(false)
    private var startedAt = Offset.Zero
    private var fingerDown = false

    private var container: LayoutCoordinates? = null
    private var listBounds by mutableStateOf(Rect.Zero)
    private var removeBounds by mutableStateOf(Rect.Zero)

    /** What each row key stands for; set by the screen. */
    var targets: Map<String, DropTarget> by mutableStateOf(emptyMap())

    private val target: DropTarget? by derivedStateOf {
        when {
            // Also below the button, where nothing else could be meant.
            dragged?.folderId != null && position.y >= removeBounds.top -> DropTarget.RemoveArea
            !listBounds.contains(position) -> null
            else -> {
                val y = position.y - listBounds.top
                listState.layoutInfo.visibleItemsInfo.firstOrNull { y >= it.offset && y < it.offset + it.size }?.let { targets[it.key] }
            }
        }
    }

    /** What letting go now would do. */
    val action: DropAction by derivedStateOf {
        val food = dragged
        if (food == null || !moved) DropAction.None else dropAction(DragItem.Food(food), target, emptyList())
    }

    /** True once a food from a folder is really on the move, so it may be headed for the remove area. */
    val removing: Boolean by derivedStateOf { moved && dragged?.folderId != null }

    fun onContainer(c: LayoutCoordinates) { container = c }
    fun onList(c: LayoutCoordinates) { boundsOf(c)?.let { listBounds = it } }
    fun onRemoveArea(c: LayoutCoordinates) { boundsOf(c)?.let { removeBounds = it } }
    private fun boundsOf(c: LayoutCoordinates): Rect? = container?.takeIf { it.isAttached }?.localBoundingBoxOf(c)

    /** False when no finger is down, as when a screen reader asks for a long press. */
    fun start(entry: FoodEntry): Boolean {
        if (!fingerDown) return false
        startedAt = position
        moved = false
        dragged = entry
        return true
    }

    private fun end() { dragged = null }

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
                if (dragged != null) {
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

    /** -1 or 1 while a dragged food is held near the top or bottom of the list, else 0. */
    fun edge(maxZone: Float): Int {
        val zone = minOf(maxZone, listBounds.height / 4) // leaves a still middle on short screens
        return when {
            dragged == null || !moved || target == DropTarget.RemoveArea -> 0
            position.y < listBounds.top + zone -> -1
            position.y > listBounds.bottom - zone -> 1
            else -> 0
        }
    }
}

/** Scrolls the list while a food is held near its top or bottom edge. */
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

/** The copy of the food that follows the finger. */
@Composable
fun DraggedFood(state: FoodDragState) {
    val entry = state.dragged ?: return
    val lift = with(LocalDensity.current) { 56.dp.toPx() }
    Surface(
        Modifier.offset { IntOffset(0, (state.position.y - lift).roundToInt()) }.fillMaxWidth().clearAndSetSemantics {},
        shape = MaterialTheme.shapes.medium, shadowElevation = 8.dp, color = MaterialTheme.colorScheme.primaryContainer,
    ) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            Text(entry.name, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("${formatCalories(entry.calories)} Cal", Modifier.padding(start = 12.dp))
        }
    }
}
