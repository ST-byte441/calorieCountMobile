package app.caloriecount.ui.weight

import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.size
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PixelMap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import app.caloriecount.MainActivity
import app.caloriecount.data.db.WeightLog
import app.caloriecount.domain.TimeOfDay
import app.caloriecount.ui.theme.CalorieTheme
import app.caloriecount.ui.theme.DarkTheme
import app.caloriecount.ui.theme.DaySun
import app.caloriecount.ui.theme.LavenderTheme
import app.caloriecount.ui.theme.LightTheme
import app.caloriecount.ui.theme.PastelSkies
import app.caloriecount.ui.theme.ScaleStyle
import app.caloriecount.ui.theme.SkyPalette
import app.caloriecount.ui.theme.SunriseSun
import app.caloriecount.ui.theme.SunsetSun
import app.caloriecount.ui.theme.WarmTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate
import java.time.LocalDateTime
import kotlin.math.abs

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h900dp-xhdpi")
class ScaleTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    private val day = LocalDate.of(2026, 12, 15)
    private val noon = day.atTime(12, 0)

    private fun show(content: @Composable () -> Unit) {
        rule.runOnUiThread { rule.activity.setContent { MaterialTheme { content() } } }
        rule.waitForIdle()
    }

    @Test fun showsWeightAndDescription() {
        var clicks = 0
        show { Scale(WeightLog(1, day, 1290, 183.6), flash = false, onClick = { clicks++ }) }
        rule.onNodeWithContentDescription("Scale, 183.6 lb. Tap to log")
            .assertIsDisplayed()
            .assertHasClickAction()
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))
            .performClick()
        assertEquals(1, clicks)
        assertTrue(rule.onAllNodesWithText("183.6", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty())
    }

    @Test fun emptyDayHasNoWeight() {
        show { Scale(null, flash = false, onClick = {}) }
        rule.onNodeWithContentDescription("Scale, no weigh-in. Tap to log").assertIsDisplayed()
        assertTrue(rule.onAllNodesWithText("lb", substring = true, useUnmergedTree = true).fetchSemanticsNodes().isEmpty())
    }

    @Test fun timeIconDescriptions() {
        val logs = listOf(
            WeightLog(1, day, 418, 182.8) to "Sunrise",
            WeightLog(2, day, 760, 182.4) to "Day",
            WeightLog(3, day, 1065, 182.9) to "Sunset",
            WeightLog(4, day, 1290, 183.0) to "Night",
            WeightLog(5, day, null, 183.1) to "No time",
        )
        show { Column { logs.forEach { (log, _) -> TimeIcon(log) } } }
        logs.forEach { (_, description) -> rule.onNodeWithContentDescription(description).assertIsDisplayed() }
    }

    /** The sky alone, 280dp wide so the scale's grid (placed at the top by default) spans it exactly. */
    private fun capture(now: LocalDateTime): PixelMap {
        show { SkyBackdrop(now, scale = { null }, modifier = Modifier.size(280.dp, 300.dp).testTag("sky")) }
        return rule.onNodeWithTag("sky").captureToImage().toPixelMap()
    }

    private fun near(a: Color, b: Color) =
        abs(a.red - b.red) + abs(a.green - b.green) + abs(a.blue - b.blue) < 0.08f

    /**
     * Where the sun or moon is drawn, as a fraction of the width, or null when the sky has none. It looks for sun and
     * moon colours in the band above the hills.
     */
    private fun skyBodyX(now: LocalDateTime): Float? {
        val px = capture(now)
        val bodyColors = listOf(DaySun, SunriseSun, SunsetSun, MoonDark, MoonLit, MoonOutline)
        val skyBottom = px.width * 66 / 280
        var sum = 0f
        var n = 0
        for (y in 0 until skyBottom) for (x in 0 until px.width) {
            val c = px[x, y]
            if (bodyColors.any { near(c, it) }) { sum += x; n++ }
        }
        return if (n == 0) null else sum / n / px.width
    }

    /** The sky colour at the top, three quarters of the way across. */
    private fun skyTop(now: LocalDateTime): Color {
        val px = capture(now)
        return px[px.width * 3 / 4, px.width * 2 / 280]
    }

    @Test fun sunAtNoonIsAtTheTopOfTheArc() {
        val x = skyBodyX(noon)!!
        assertTrue("sun at $x", abs(x - 0.5f) < 0.05f)
    }

    @Test fun moonAt7pmIsNearTheLeftEnd() {
        val x = skyBodyX(day.atTime(19, 0))!!
        assertTrue("moon at $x", x < 0.2f)
    }

    @Test fun skyColourFollowsTheTimeOfDay() {
        val hours = mapOf(
            TimeOfDay.SUNRISE to 7, TimeOfDay.MIDDAY to 11, TimeOfDay.AFTERNOON to 14,
            TimeOfDay.SUNSET to 17, TimeOfDay.NIGHT to 23,
        )
        for ((window, hour) in hours) {
            val c = skyTop(day.atTime(hour, 0))
            assertTrue("$window sky $c", near(c, PastelSkies.getValue(window).top))
        }
        val tops = TimeOfDay.entries.map { PastelSkies.getValue(it).top }
        for (i in tops.indices) for (j in i + 1 until tops.size) assertTrue("skies $i and $j", !near(tops[i], tops[j]))
    }

    /** Light's skies, as they were before there were themes. */
    @Test fun lightSkiesAreUnchanged() {
        fun sky(vararg c: Long) = SkyPalette(Color(c[0]), Color(c[1]), Color(c[2]), Color(c[3]), Color(c[4]), Color(c[5]), Color(c[6]), Color(c[7]))
        val before = mapOf(
            TimeOfDay.SUNRISE to sky(0xFFFEDCBE, 0xFFFEF0F3, 0xFFFEDCC0, 0xFFFDD0BC, 0xFFFEDFCF, 0xFFD7B09E, 0xFFFFC94A, 0xFFFFE6B0),
            TimeOfDay.MIDDAY to sky(0xFFFDEFC6, 0xFFFAEEF6, 0xFFF6E4CC, 0xFFF1DCCB, 0xFFF3E3DA, 0xFFCDB695, 0xFFF6C443, 0xFFFFF8DE),
            TimeOfDay.AFTERNOON to sky(0xFFD2D8FB, 0xFFECEBFD, 0xFFCDD3F8, 0xFFC3CAF5, 0xFFC9CFF6, 0xFF9EA5DA, 0xFFF6C443, 0xFFF2F3FF),
            TimeOfDay.SUNSET to sky(0xFFF6CAE2, 0xFFF7E6F8, 0xFFEDC6E2, 0xFFE1BEE9, 0xFFE5C4EB, 0xFFC691B7, 0xFFD9433A, 0xFFFFE3DC),
            TimeOfDay.NIGHT to sky(0xFFBBA8EE, 0xFFEEE4FD, 0xFFC3B0EF, 0xFFB5A4EA, 0xFFC9B8F1, 0xFF8F7BCB, 0xFFF6C443, 0xFFF4DEFD),
        )
        assertEquals(before, LightTheme.style.weight.skies)
        assertEquals(ScaleStyle(Color(0xFFE8DEF8), Color(0xFFB9A8D8), Color(0xFFD6C8EF), Color(0xFF21182E)), LightTheme.style.weight.scale)
    }

    @Test fun eachThemeHasItsOwnSkyAndScale() {
        for (theme in listOf(DarkTheme, WarmTheme, LavenderTheme)) {
            rule.runOnUiThread {
                rule.activity.setContent {
                    CalorieTheme(theme) {
                        Box(Modifier.size(280.dp, 300.dp).testTag("sky")) {
                            SkyBackdrop(day.atTime(17, 0), scale = { null }, modifier = Modifier.matchParentSize())
                            Scale(null, flash = false, onClick = {})
                        }
                    }
                }
            }
            rule.waitForIdle()
            rule.mainClock.advanceTimeBy(2_000) // the sky fades between themes
            val px = rule.onNodeWithTag("sky").captureToImage().toPixelMap()
            fun at(x: Int, y: Int) = px[px.width * x / 280, px.width * y / 280]
            val style = theme.style.weight
            assertTrue("sky ${at(210, 2)}", near(at(210, 2), style.skies.getValue(TimeOfDay.SUNSET).top))
            assertTrue("scale ${at(140, 200)}", near(at(140, 200), style.scale.platform))
            assertTrue("foot pad ${at(106, 200)}", near(at(106, 200), style.scale.footPad))
        }
    }

    @Test fun captionIsInsideTheCard() {
        show { Scale(null, flash = false, onClick = {}) }
        rule.onNodeWithText("Tap the scale to log").assertIsDisplayed()
    }
}
