package app.caloriecount.ui.weight

import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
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
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h900dp-xhdpi")
class ScaleTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    private val day = LocalDate.of(2026, 12, 15)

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
}
