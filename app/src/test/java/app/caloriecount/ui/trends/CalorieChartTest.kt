package app.caloriecount.ui.trends

import androidx.activity.compose.setContent
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import app.caloriecount.MainActivity
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate

/** Vico throws if an axis label is blank, which happened when the chart still held a longer period's data. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h900dp-xhdpi")
class CalorieChartTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    private fun bars(start: LocalDate, days: Int) = List(days) {
        val kind = BarKind.entries[it % BarKind.entries.size]
        CalorieBar(start.plusDays(it.toLong()), if (kind == BarKind.OVER) 2500 else if (kind == BarKind.NORMAL) 1500 else 0, 2000, kind)
    }

    private fun showInTurn(vararg periods: List<CalorieBar>) {
        var current by mutableStateOf(periods.first())
        rule.runOnUiThread { rule.activity.setContent { MaterialTheme { CalorieChart(current, onDayClick = {}) } } }
        settle()
        periods.drop(1).forEach { next ->
            rule.runOnUiThread { current = next }
            settle()
        }
    }

    /** The chart prepares its data on another thread, so give it real time and draw between frames. */
    private fun settle() = repeat(15) {
        rule.mainClock.advanceTimeBy(100)
        rule.waitForIdle()
        rule.runOnUiThread {
            val v = rule.activity.window.decorView
            v.draw(android.graphics.Canvas(android.graphics.Bitmap.createBitmap(v.width, v.height, android.graphics.Bitmap.Config.ARGB_8888)))
        }
        Thread.sleep(20)
    }

    private val week = bars(LocalDate.of(2026, 12, 14), 7)
    private val december = bars(LocalDate.of(2026, 12, 1), 31)
    private val november = bars(LocalDate.of(2026, 11, 1), 30)
    private val february = bars(LocalDate.of(2026, 2, 1), 28)
    private val quarter = bars(LocalDate.of(2026, 9, 21), 91)

    @Test fun threeMonthsToMonth() = showInTurn(quarter, december)
    @Test fun threeMonthsToWeek() = showInTurn(quarter, week)
    @Test fun monthToWeek() = showInTurn(december, week)
    @Test fun longMonthToShorterMonth() = showInTurn(december, november, february)
    @Test fun shorterToLonger() = showInTurn(week, december, quarter)
    @Test fun quickSwitching() = showInTurn(week, quarter, december, week, quarter, week, december, february)
}
