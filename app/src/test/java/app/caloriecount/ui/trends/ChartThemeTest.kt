package app.caloriecount.ui.trends

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.compose.setContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import app.caloriecount.MainActivity
import app.caloriecount.ui.theme.AppTheme
import app.caloriecount.ui.theme.CalorieTheme
import app.caloriecount.ui.theme.DarkTheme
import app.caloriecount.ui.theme.GlassTheme
import app.caloriecount.ui.theme.LightTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate
import kotlin.math.abs

/** Axis labels and grid lines come from the app's theme, not from the chart library or the phone. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h900dp-xhdpi")
class ChartThemeTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    private fun draw(theme: AppTheme): Bitmap {
        val start = LocalDate.of(2026, 12, 14)
        val bars = List(7) { CalorieBar(start.plusDays(it.toLong()), 1500, 2000, BarKind.NORMAL) }
        rule.runOnUiThread { rule.activity.setContent { CalorieTheme(theme) { CalorieChart(bars, onDayClick = {}) } } }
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
        return bitmap
    }

    private fun near(a: Color, b: Color, by: Float = 0.1f) = abs(a.red - b.red) + abs(a.green - b.green) + abs(a.blue - b.blue) < by

    /** Every color under the bars, where the day names are. */
    private fun Bitmap.dayNames(): List<Color> =
        (with(rule.density) { 196 * density }.toInt() until with(rule.density) { 216 * density }.toInt())
            .flatMap { y -> (width / 8 until width).map { x -> Color(getPixel(x, y)) } }

    @Test fun labelsFollowTheTheme() {
        val colors = draw(DarkTheme).dayNames()
        assertTrue("the theme's label color", colors.any { near(it, DarkTheme.colors.onSurfaceVariant) })
        val background = DarkTheme.style.background.base.luminance()
        assertTrue("no dark letters on the dark background", colors.none { it.luminance() < background - 0.005f })
    }

    @Test fun labelsIgnoreThePhone() {
        RuntimeEnvironment.setQualifiers("+night")
        rule.activityRule.scenario.recreate()
        val colors = draw(LightTheme).dayNames()
        assertTrue("the theme's label color", colors.any { near(it, LightTheme.colors.onSurfaceVariant) })
        assertTrue("no white letters", colors.none { near(it, Color.White, 0.005f) })
    }

    @Test fun goalLineStillReachesBothEdges() {
        for (theme in listOf(DarkTheme, GlassTheme)) {
            val bitmap = draw(theme)
            val goal = theme.colors.onSurfaceVariant
            val line = (0 until bitmap.height).map { y -> (0 until bitmap.width).filter { near(Color(bitmap.getPixel(it, y)), goal, 0.06f) } }
                .filter { it.size > 200 }.first()
            assertTrue("ends at ${line.last()} of ${bitmap.width}", line.last() >= bitmap.width - 40) // a glass panel has padding
            assertTrue("starts at ${line.first()}", line.first() < bitmap.width / 8)
        }
    }
}
