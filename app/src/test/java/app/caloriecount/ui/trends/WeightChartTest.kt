package app.caloriecount.ui.trends

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.compose.setContent
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import app.caloriecount.MainActivity
import app.caloriecount.data.db.WeightLog
import app.caloriecount.domain.Period
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h900dp-xhdpi")
class WeightChartTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    private val weighIn = listOf(WeightLog(date = LocalDate.of(2026, 12, 14), minuteOfDay = null, weightLb = 180.0))
    private val month = Period(LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 31))
    private val quarter = Period(LocalDate.of(2026, 9, 21), LocalDate.of(2026, 12, 20))

    private fun settledImage(): Bitmap {
        lateinit var image: Bitmap
        repeat(15) {
            rule.mainClock.advanceTimeBy(100)
            rule.waitForIdle()
            rule.runOnUiThread {
                val v = rule.activity.window.decorView
                image = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
                v.draw(Canvas(image))
            }
            Thread.sleep(20)
        }
        return image
    }

    private fun show(first: Period, then: Period? = null): Bitmap {
        rule.runOnUiThread { rule.activity.setContent {} } // or Compose would keep the previous chart and its data
        rule.waitForIdle()
        var period by mutableStateOf(first)
        rule.runOnUiThread { rule.activity.setContent { MaterialTheme { WeightChart(weighIn, null, period) } } }
        val image = settledImage()
        if (then == null) return image
        rule.runOnUiThread { period = then }
        return settledImage()
    }

    /** The same weigh-ins in another period must look as if the chart had opened on that period. */
    @Test fun datesStayRightWhenOnlyThePeriodChanges() {
        val blank = settledImage()
        val expected = show(month)
        assertFalse("the chart didn't draw", expected.sameAs(blank))
        assertTrue(show(quarter, then = month).sameAs(expected))
    }
}
