package app.caloriecount.ui.common

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.collectLatest

/**
 * An item [T] being dragged over a list by its handle; letting go does [A]. The handle starts the drag with [start]
 * ([dragHandle]), but the pointer is followed on the container around the list ([trackPointer]), because the row itself
 * can scroll out of the list during the drag. All positions are in the container.
 */
@Stable
abstract class HandleDragState<T : Any, A>(val listState: LazyListState) {
    /** Set as soon as a handle is touched; it only counts as a drag once the finger moves. */
    protected var held by mutableStateOf<T?>(null)
        private set
    var position by mutableStateOf(Offset.Zero)
        private set
    /** False until the finger really moves, so a touch alone never scrolls, drops or shows anything. */
    protected var moved by mutableStateOf(false)
        private set
    private var startedAt = Offset.Zero
    private var fingerDown = false

    private var container: LayoutCoordinates? = null
    protected var listBounds by mutableStateOf(Rect.Zero)
        private set

    /** The item on the move, once the finger has moved. */
    val dragged: T? by derivedStateOf { held.takeIf { moved } }

    /** What letting go now would do. */
    abstract val action: A

    /** False where holding the item near an edge shouldn't scroll the list. */
    protected open val canScroll: Boolean get() = true

    fun onContainer(c: LayoutCoordinates) { container = c }
    fun onList(c: LayoutCoordinates) { boundsOf(c)?.let { listBounds = it } }
    protected fun boundsOf(c: LayoutCoordinates): Rect? = container?.takeIf { it.isAttached }?.localBoundingBoxOf(c)

    /** False when no finger is down, as when a screen reader activates the handle. */
    fun start(item: T): Boolean {
        if (!fingerDown || held != null) return false
        startedAt = position
        moved = false
        held = item
        return true
    }

    private fun end() { held = null; moved = false }

    /** Follows one finger. While dragging it takes every event first, so the list doesn't scroll and no row is tapped. */
    suspend fun PointerInputScope.trackPointer(onDrop: (A) -> Unit) = awaitEachGesture {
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
            held == null || !moved || !canScroll -> 0
            position.y < listBounds.top + zone -> -1
            position.y > listBounds.bottom - zone -> 1
            else -> 0
        }
    }
}

/** A row's drag handle: touching it picks up [item] at once, and the drag begins when the finger moves past the touch slop. */
fun <T : Any> Modifier.dragHandle(state: HandleDragState<T, *>, item: T): Modifier = pointerInput(state, item) {
    awaitEachGesture {
        val down = awaitFirstDown()
        // Taken, so the row under the handle isn't pressed too.
        if (state.start(item)) down.consume()
    }
}

/** Scrolls the list while an item is held near its top or bottom edge. */
@Composable
fun DragAutoScroll(state: HandleDragState<*, *>) {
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

/** The copy of the dragged item that follows the finger. [width] is narrower for short rows, where it would hide the insert line. */
@Composable
fun DraggedCopy(state: HandleDragState<*, *>, width: Modifier = Modifier.fillMaxWidth(), content: @Composable RowScope.() -> Unit) {
    val lift = with(LocalDensity.current) { 56.dp.toPx() }
    Surface(
        Modifier.offset { IntOffset(0, (state.position.y - lift).roundToInt()) }.then(width).clearAndSetSemantics {},
        shape = MaterialTheme.shapes.medium, shadowElevation = 8.dp, color = MaterialTheme.colorScheme.primaryContainer,
    ) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), content = content)
    }
}
