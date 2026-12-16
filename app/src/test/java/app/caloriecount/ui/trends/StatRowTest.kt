package app.caloriecount.ui.trends

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import app.caloriecount.MainActivity
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Three tiles on a narrow phone with the largest font size: numbers stay on one line and are never cut off. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w360dp-h800dp-xhdpi")
class StatRowTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    private fun layout(text: String): TextLayoutResult {
        val results = mutableListOf<TextLayoutResult>()
        rule.onNodeWithText(text).fetchSemanticsNode().config[SemanticsActions.GetTextLayoutResult].action!!(results)
        return results.first()
    }

    private val texts = listOf("13,860", "59,400", "−12.4 lb", "avg/day", "avg/week", "avg/month")

    private fun show(width: Int, fontScale: Float) {
        rule.runOnUiThread {
            rule.activity.setContent {
                val d = LocalDensity.current
                CompositionLocalProvider(LocalDensity provides Density(d.density, fontScale = fontScale)) {
                    MaterialTheme {
                        Box(Modifier.width(width.dp)) {
                            StatRow(listOf(StatTile("13,860", "avg/day"), StatTile("59,400", "avg/week"), StatTile("−12.4 lb", "avg/month")))
                        }
                    }
                }
            }
        }
        rule.waitForIdle()
    }

    private fun top(text: String) = rule.onNodeWithText(text).fetchSemanticsNode().boundsInRoot.top

    private fun assertNothingCutOff() {
        for (t in texts) {
            val l = layout(t)
            assertEquals("$t lines", 1, l.lineCount)
            assertFalse("$t overflows", l.hasVisualOverflow)
        }
    }

    /** 328dp: a 360dp phone minus the screen's 16dp padding on each side. Shrinking is enough, so one row. */
    @Test fun valuesStayOnOneLineAtLargeFontScale() {
        show(328, 2f)
        assertNothingCutOff()
        assertEquals(top("13,860"), top("−12.4 lb"), 0.5f)
    }

    /** Too narrow even at the smallest text: the tiles wrap onto another row rather than cutting anything off. */
    @Test fun tilesWrapWhenShrinkingCannotFit() {
        show(200, 2f)
        assertNothingCutOff()
        assertTrue(top("−12.4 lb") > top("13,860"))
    }
}
