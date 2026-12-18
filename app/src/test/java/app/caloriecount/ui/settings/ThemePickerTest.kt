package app.caloriecount.ui.settings

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import app.caloriecount.CalorieApp
import app.caloriecount.MainActivity
import app.caloriecount.settings.ThemeChoice
import app.caloriecount.ui.theme.DarkTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h900dp-xhdpi")
class ThemePickerTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    private val names = listOf("Match phone", "Light", "Dark", "Refined Lavender", "Warm Editorial", "Airy Glass")
    private val isRadio = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton)

    /** The settings file outlives each test. */
    @After fun backToLight() {
        val settings = (rule.activity.application as CalorieApp).container.settings
        runBlocking(Dispatchers.IO) { settings.setTheme(ThemeChoice.LIGHT) }
    }

    private fun openSettings() = rule.onNode(hasText("Settings") and hasClickAction()).performClick()
    private fun option(name: String) = rule.onNode(hasText(name) and isRadio)
    private fun background(): Color = rule.onRoot().captureToImage().toPixelMap()[2, 2]

    @Test fun lightIsSelectedAtFirst() {
        openSettings()
        for (name in names) option(name).performScrollTo().let { if (name == "Light") it.assertIsSelected() else it.assertIsNotSelected() }
        val shown = rule.onAllNodes(isRadio).fetchSemanticsNodes().mapNotNull { it.config[SemanticsProperties.Text].joinToString("") }
        assertEquals(names, shown.filter { it in names })
    }

    @Test fun tappingChangesTheApp() {
        openSettings()
        option("Dark").performScrollTo().performClick()
        rule.waitUntil(10_000) { background() == DarkTheme.style.background.base }
        option("Dark").assertIsSelected()
        option("Light").assertIsNotSelected()
        rule.activityRule.scenario.recreate()
        rule.waitForIdle()
        assertEquals(DarkTheme.style.background.base, background())
        option("Dark").performScrollTo().assertIsSelected()
    }

    @Test @Config(qualifiers = "w320dp-h900dp-xhdpi", fontScale = 1.3f)
    fun pickerFitsNarrowLargeText() {
        openSettings()
        for (name in names) {
            option(name).performScrollTo().assertIsDisplayed().assertHeightIsAtLeast(48.dp).assertWidthIsAtLeast(48.dp)
            val layouts = mutableListOf<TextLayoutResult>()
            val read = rule.onNode(hasText(name) and !isRadio, useUnmergedTree = true).fetchSemanticsNode().config[SemanticsActions.GetTextLayoutResult]
            assertTrue(read.action!!(layouts))
            val l = layouts.single()
            assertTrue("$name fits", l.multiParagraph.height <= l.size.height + 1 && (0 until l.lineCount).all { l.getLineRight(it) - l.getLineLeft(it) <= l.size.width + 1 })
            assertFalse("$name is shortened", (0 until l.lineCount).any { l.isLineEllipsized(it) })
            // A word broken across lines reads badly: each line must end at a space or the end.
            for (i in 0 until l.lineCount - 1) assertTrue("$name breaks mid-word", name[l.getLineEnd(i) - 1] == ' ')
        }
    }
}
