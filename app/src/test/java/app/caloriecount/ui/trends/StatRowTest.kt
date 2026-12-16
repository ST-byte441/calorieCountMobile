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

    @Test fun valuesStayOnOneLineAtLargeFontScale() {
        // 328dp: a 360dp phone minus the screen's 16dp padding on each side.
        rule.runOnUiThread {
            rule.activity.setContent {
                val d = LocalDensity.current
                CompositionLocalProvider(LocalDensity provides Density(d.density, fontScale = 2f)) {
                    MaterialTheme {
                        Box(Modifier.width(328.dp)) {
                            StatRow(listOf(StatTile("13,860", "avg/day"), StatTile("59,400", "avg/week"), StatTile("−12.4 lb", "avg/month")))
                        }
                    }
                }
            }
        }
        rule.waitForIdle()
        for (t in listOf("13,860", "59,400", "−12.4 lb", "avg/month")) {
            val l = layout(t)
            assertEquals("$t lines", 1, l.lineCount)
            assertFalse("$t overflows", l.hasVisualOverflow)
        }
    }
}
