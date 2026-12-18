package app.caloriecount.ui

import androidx.activity.compose.setContent
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.text.TextLayoutResult
import app.caloriecount.MainActivity
import app.caloriecount.settings.ThemeChoice
import app.caloriecount.ui.theme.label
import app.caloriecount.ui.update.UpdateBanner
import app.caloriecount.update.Release
import app.caloriecount.update.UpdateState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Button labels must stay on one line; a squeezed button stacks its letters vertically. */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h900dp-xhdpi")
class ButtonLayoutTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    private fun assertButtonsOnOneLine(vararg expected: String) {
        rule.waitForIdle()
        val isText = SemanticsMatcher.keyIsDefined(SemanticsProperties.Text)
        val labels = rule.onAllNodes(isText and hasAnyAncestor(hasClickAction()), useUnmergedTree = true)
            .fetchSemanticsNodes()
            .associate { node ->
                val layouts = mutableListOf<TextLayoutResult>()
                node.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(layouts)
                node.config[SemanticsProperties.Text].joinToString("") to layouts.single().lineCount
            }
        assertTrue("missing buttons in ${labels.keys}", labels.keys.containsAll(expected.toList()))
        // Theme names may wrap between words; ThemePickerTest covers them.
        val themes = ThemeChoice.entries.map { it.label }
        assertEquals("labels that wrap", emptyMap<String, Int>(), labels.filter { (label, lines) -> lines > 1 && label !in themes })
    }

    private fun openManualEntry() {
        rule.onNodeWithText("+ Add food").performClick()
        rule.onNodeWithText("Enter calories").performClick()
    }

    private fun openTab(label: String) = rule.onNode(hasText(label) and hasClickAction()).performClick()

    @Test fun manualEntry() {
        openManualEntry()
        assertButtonsOnOneLine("Estimate with AI", "Enter calories", "Save")
    }

    @Test @Config(qualifiers = "w320dp-h900dp-xhdpi", fontScale = 1.3f)
    fun manualEntryNarrowLargeText() {
        openManualEntry()
        assertButtonsOnOneLine("Estimate with AI", "Enter calories", "Save")
    }

    @Test @Config(qualifiers = "w320dp-h900dp-xhdpi", fontScale = 1.3f)
    fun trendsNarrowLargeText() { openTab("Trends"); assertButtonsOnOneLine() }

    @Test @Config(qualifiers = "w320dp-h900dp-xhdpi", fontScale = 1.3f)
    fun weightNarrowLargeText() { openTab("Weight"); assertButtonsOnOneLine() }

    @Test @Config(qualifiers = "w320dp-h900dp-xhdpi", fontScale = 1.3f)
    fun weightSheetNarrowLargeText() {
        openTab("Weight")
        rule.onNode(hasContentDescription("Scale, ", substring = true)).performClick()
        rule.waitUntilAtLeastOneExists(hasText("New weigh-in"), 10_000)
        assertButtonsOnOneLine("Save weight")
    }

    @Test @Config(qualifiers = "w320dp-h900dp-xhdpi", fontScale = 1.3f)
    fun settingsNarrowLargeText() { openTab("Settings"); assertButtonsOnOneLine("Export now", "Import") }

    @Test @Config(qualifiers = "w320dp-h900dp-xhdpi", fontScale = 1.3f)
    fun updateBannerNarrowLargeText() {
        val release = Release("1.10.12", "- Notes", "", 1, "")
        rule.runOnUiThread {
            rule.activity.setContent { MaterialTheme { UpdateBanner(UpdateState.Available(release), {}, {}, {}, {}) } }
        }
        assertButtonsOnOneLine("Later", "Update")
    }
}
