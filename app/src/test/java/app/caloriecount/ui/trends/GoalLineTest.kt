package app.caloriecount.ui.trends

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import androidx.activity.compose.setContent
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import app.caloriecount.MainActivity
import app.caloriecount.ui.theme.CalorieTheme
import app.caloriecount.ui.theme.LightTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.LocalDate

/** The dashed goal line crosses the whole calorie chart, not only from the middle of the first bar to the middle of the last. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h900dp-xhdpi")
class GoalLineTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    private val goalColor = LightTheme.colors.onSurfaceVariant.toArgb()
    private val barColor = LightTheme.colors.primary.toArgb()

    /** Draws the chart for days that all have a 1,500 Cal bar, under [goals]. */
    private fun draw(name: String, goals: List<Int>): Bitmap {
        val start = LocalDate.of(2026, 12, 14)
        val bars = goals.mapIndexed { i, g -> CalorieBar(start.plusDays(i.toLong()), 1500, g, BarKind.NORMAL) }
        rule.runOnUiThread { rule.activity.setContent { CalorieTheme { CalorieChart(bars, onDayClick = {}) } } }
        lateinit var bitmap: Bitmap
        // The chart prepares its data on another thread, so give it real time and draw between frames.
        repeat(20) {
            rule.mainClock.advanceTimeBy(200)
            rule.waitForIdle()
            rule.runOnUiThread {
                val v = rule.activity.window.decorView
                bitmap = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888).also { v.draw(Canvas(it)) }
            }
            Thread.sleep(20)
        }
        File("build/screenshots/$name.png").apply { parentFile!!.mkdirs() }.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        return bitmap
    }

    /** The x positions of [color] in each row that has at least [atLeast] pixels of it. */
    private fun Bitmap.rowsOf(color: Int, atLeast: Int): Map<Int, List<Int>> =
        (0 until height).associateWith { y -> (0 until width).filter { getPixel(it, y) == color } }.filterValues { it.size >= atLeast }

    private fun assertEdgeToEdge(bitmap: Bitmap) {
        val line = bitmap.rowsOf(goalColor, 100).values.first()
        val firstBarLeft = bitmap.rowsOf(barColor, 1).values.minOf { it.first() }
        // One gap between dashes is 8 px.
        assertTrue("ends at ${line.last()} of ${bitmap.width}", line.last() >= bitmap.width - 12)
        assertTrue("starts at ${line.first()}, the first bar at $firstBarLeft", line.first() < firstBarLeft)
    }

    @Test fun weekReachesBothEdges() {
        val bitmap = draw("goal-week", List(7) { 2000 })
        assertEdgeToEdge(bitmap)
        val line = bitmap.rowsOf(goalColor, 100).values.first()
        val firstBarLeft = bitmap.rowsOf(barColor, 1).values.minOf { it.first() }
        assertTrue("the line starts well before Monday's bar", firstBarLeft - line.first() > 20)
    }

    @Test fun monthReachesBothEdges() = assertEdgeToEdge(draw("goal-month", List(31) { 2000 }))

    @Test fun threeMonthsReachBothEdges() = assertEdgeToEdge(draw("goal-quarter", List(91) { 2000 }))

    /** A goal above every bar still fits in the chart, and each day keeps the goal it had. */
    @Test fun changedGoalStepsBetweenDays() {
        val bitmap = draw("goal-changed", List(3) { 1800 } + List(4) { 2400 })
        // The axis labels below the bars have the same color.
        val lastBarRow = bitmap.rowsOf(barColor, 1).keys.last()
        val rows = bitmap.rowsOf(goalColor, 60).filterKeys { it < lastBarRow }
        val lower = rows.entries.last().value
        // A label can sit on the same row as the goal, left of where the chart starts.
        val upper = rows.entries.first().value.filter { it >= lower.first() }
        assertTrue("the later goal reaches the right edge", upper.last() >= bitmap.width - 12)
        assertTrue("the earlier goal stops where the later one starts", lower.last() <= upper.first() + 12)
        assertTrue("with no gap between them", upper.first() - lower.last() <= 20)
    }

    /** With every day under the goal, the line is at the very top of the chart, where half of it could be cut off. */
    @Test fun goalAboveEveryBarKeepsItsThickness() {
        val bitmap = draw("goal-week", List(7) { 2000 })
        val firstBarTop = bitmap.rowsOf(barColor, 1).keys.first()
        // 1.5 dp is 3 px; its blended edges and the light grid line behind it don't count.
        val rows = (0 until firstBarTop).count { y -> (0 until bitmap.width).count { Color.red(bitmap.getPixel(it, y)) < 130 } >= 200 }
        assertTrue("$rows solid rows", rows >= 2)
    }

    @Test fun runsJoinDaysWithTheSameGoal() {
        assertEquals(
            listOf(GoalRun(0, 1, 1800), GoalRun(2, 2, 2000), GoalRun(3, 4, 1800)), goalRuns(listOf(1800, 1800, 2000, 1800, 1800)),
        )
        assertEquals(listOf(GoalRun(0, 0, 2000)), goalRuns(listOf(2000)))
        assertEquals(emptyList<GoalRun>(), goalRuns(emptyList()))
    }
}
