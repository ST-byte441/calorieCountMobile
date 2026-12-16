package app.caloriecount.ui.weight

import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.Modifier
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
import androidx.compose.ui.test.performClick
import app.caloriecount.MainActivity
import app.caloriecount.data.db.WeightLog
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
        show { Scale(WeightLog(1, day, 1290, 183.6), noon, flash = false, onClick = { clicks++ }) }
        rule.onNodeWithContentDescription("Scale, 183.6 lb. Tap to log")
            .assertIsDisplayed()
            .assertHasClickAction()
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))
            .performClick()
        assertEquals(1, clicks)
        assertTrue(rule.onAllNodesWithText("183.6", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty())
    }

    @Test fun emptyDayHasNoWeight() {
        show { Scale(null, noon, flash = false, onClick = {}) }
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

    /**
     * Where the sun or moon is drawn, as a fraction of the scale's width, or null when the sky is empty. It looks
     * for pixels that differ from the background in the band above the platform.
     */
    private fun skyBodyX(shown: WeightLog?, now: LocalDateTime): Float? {
        show { Scale(shown, now, flash = false, onClick = {}, modifier = Modifier.testTag("scale")) }
        val px = rule.onNodeWithTag("scale").captureToImage().toPixelMap()
        val bg = px[0, 0]
        val skyBottom = px.height * 48 / 206
        var sum = 0f
        var n = 0
        for (y in 0 until skyBottom) for (x in 0 until px.width) {
            val c = px[x, y]
            if (abs(c.red - bg.red) + abs(c.green - bg.green) + abs(c.blue - bg.blue) > 0.3f) { sum += x; n++ }
        }
        return if (n == 0) null else sum / n / px.width
    }

    @Test fun skyFollowsTheClockNotTheWeighIn() {
        // Weighed in at 7 am (sun far left), but it's noon now: the sun is at the top of the arc, in the middle.
        val x = skyBodyX(WeightLog(1, day, 420, 182.0), noon)!!
        assertTrue("sun at $x", abs(x - 0.5f) < 0.05f)
    }

    @Test fun untimedWeighInStillHasASky() {
        // 7 pm: the moon is near the left end of the arc.
        val x = skyBodyX(WeightLog(1, day, null, 182.0), day.atTime(19, 0))!!
        assertTrue("moon at $x", x < 0.2f)
    }

    @Test fun dayWithNoWeighInStillHasASky() {
        assertTrue(skyBodyX(null, noon) != null)
    }
}
