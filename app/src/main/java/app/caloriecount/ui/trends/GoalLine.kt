package app.caloriecount.ui.trends

import com.patrykandpatrick.vico.compose.cartesian.CartesianDrawingContext
import com.patrykandpatrick.vico.compose.cartesian.decoration.Decoration
import com.patrykandpatrick.vico.compose.common.component.LineComponent
import com.patrykandpatrick.vico.compose.common.data.ExtraStore

/** Days [first] to [last], by index, that share the same [goal]. */
internal data class GoalRun(val first: Int, val last: Int, val goal: Int)

internal fun goalRuns(goals: List<Int>): List<GoalRun> = buildList {
    goals.forEachIndexed { i, goal ->
        val previous = lastOrNull()
        if (previous?.goal == goal) set(lastIndex, previous.copy(last = i)) else add(GoalRun(i, i, goal))
    }
}

/**
 * The daily goal across the whole chart, stepping halfway between two days when it changed. A line series can't do this:
 * it runs from the middle of the first bar to the middle of the last, and slopes between goals.
 */
internal class GoalLine(private val line: LineComponent, private val goals: (ExtraStore) -> List<Int>) : Decoration {
    override fun drawOverLayers(context: CartesianDrawingContext) {
        with(context) {
            val goals = goals(model.extraStore)
            val y = ranges.getYRange(null)
            val bounds = layerBounds
            val contentLeft = bounds.left - scroll
            val contentRight = maxOf(bounds.right, contentLeft + layerDimensions.getContentWidth(this))
            /** The middle of the day at [index]. */
            fun middle(index: Int) = contentLeft + layerDimensions.startPadding + index * layerDimensions.xSpacing
            canvas.save()
            // Only the sides need clipping, for scrolling. A goal above every bar sits on the top edge, and half of it is outside.
            canvas.clipRect(bounds.left, 0f, bounds.right, bounds.bottom)
            goalRuns(goals).forEach { run ->
                line.drawHorizontal(
                    this,
                    left = if (run.first == 0) contentLeft else middle(run.first) - layerDimensions.xSpacing / 2,
                    right = if (run.last == goals.lastIndex) contentRight else middle(run.last) + layerDimensions.xSpacing / 2,
                    y = bounds.bottom - ((run.goal - y.minY) / y.length * bounds.height).toFloat(),
                )
            }
            canvas.restore()
        }
    }
}
