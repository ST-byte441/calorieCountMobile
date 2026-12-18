package app.caloriecount.ui.theme

import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.graphics.drawable.ColorDrawable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import app.caloriecount.CalorieApp
import app.caloriecount.MainActivity
import app.caloriecount.settings.ThemeChoice
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h900dp-xhdpi")
class ThemeChoiceTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    private val container get() = (rule.activity.application as CalorieApp).container

    /** The settings file outlives each test. */
    @After fun backToLight() = choose(ThemeChoice.LIGHT)

    private fun choose(choice: ThemeChoice) {
        val c = container
        runBlocking(Dispatchers.IO) { c.settings.setTheme(choice) }
        rule.waitUntil(10_000) { c.theme.value == choice }
        rule.waitForIdle()
    }

    /** The bottom bar's color, from its far left edge. */
    private fun barColor(): Color = rule.onRoot().captureToImage().toPixelMap().let { it[2, it.height - 4] }
    private fun tab(label: String) = rule.onNode(hasText(label) and hasClickAction())

    private fun setPhone(qualifier: String) {
        RuntimeEnvironment.setQualifiers(qualifier)
        rule.activityRule.scenario.recreate() // what Android does when the phone switches
        rule.waitForIdle()
    }

    @Test fun matchPhoneFollowsThePhone() {
        choose(ThemeChoice.MATCH_PHONE)
        tab("Weight").performClick()
        assertEquals(LightTheme.colors.surfaceContainer, barColor())
        setPhone("+night")
        assertEquals(DarkTheme.colors.surfaceContainer, barColor())
        tab("Weight").assertIsSelected()
        setPhone("+notnight")
        assertEquals(LightTheme.colors.surfaceContainer, barColor())
    }

    @Test fun otherChoicesIgnoreThePhone() {
        setPhone("+night")
        assertEquals(LightTheme.colors.surfaceContainer, barColor())
    }

    @Test fun changingThemeKeepsTheScreen() {
        tab("+ Add food").performClick()
        val field = hasText("What did you eat?") and hasSetTextAction()
        rule.waitUntilExactlyOneExists(field, 10_000)
        rule.onNode(field).performTextInput("Pizza")
        choose(ThemeChoice.DARK)
        rule.onNode(hasText("Pizza") and hasSetTextAction()).assertExists()
    }

    @Test fun firstFrameHasTheSavedTheme() {
        choose(ThemeChoice.DARK)
        rule.mainClock.autoAdvance = false
        rule.activityRule.scenario.recreate()
        val window = (rule.activity.window.decorView.background as ColorDrawable).color
        assertEquals(DarkTheme.style.background.base.toArgb(), window)
        rule.mainClock.advanceTimeByFrame()
        assertEquals(DarkTheme.colors.surfaceContainer, barColor())
    }

    @Test fun statusBarIconsMatch() {
        for (choice in ThemeChoice.entries) {
            choose(choice)
            val window = rule.activity.window
            assertEquals("$choice", choice != ThemeChoice.DARK, WindowCompat.getInsetsController(window, window.decorView).isAppearanceLightStatusBars)
        }
    }

    /** Android would otherwise restart the screen, closing open sheets and losing what was typed in them. */
    @Test fun phoneSwitchingKeepsWhatWasTyped() {
        choose(ThemeChoice.MATCH_PHONE)
        tab("+ Add food").performClick()
        val field = hasText("What did you eat?") and hasSetTextAction()
        rule.waitUntilExactlyOneExists(field, 10_000)
        rule.onNode(field).performTextInput("Pizza")

        val activity = rule.activity
        val info = activity.packageManager.getActivityInfo(activity.componentName, 0)
        assertTrue("the activity handles the switch itself", info.configChanges and ActivityInfo.CONFIG_UI_MODE != 0)
        RuntimeEnvironment.setQualifiers("+night")
        rule.runOnUiThread { activity.onConfigurationChanged(activity.resources.configuration); dispatchToEveryWindow(activity.resources.configuration) }
        rule.waitForIdle()

        assertEquals(DarkTheme.colors.surfaceContainer, barColor())
        rule.onNode(hasText("Pizza") and hasSetTextAction()).assertExists()
        RuntimeEnvironment.setQualifiers("+notnight")
    }

    private fun dispatchToEveryWindow(config: Configuration) =
        rule.activity.window.decorView.dispatchConfigurationChanged(config)

    /** The status and navigation bars must be left room for once, not once by the app and again by Today. */
    @Test fun systemBarsAreLeftRoomForOnce() {
        fun top() = rule.onNodeWithContentDescription("Previous day").fetchSemanticsNode().boundsInRoot.top
        fun gap() = tab("Today").fetchSemanticsNode().boundsInRoot.top - tab("+ Add food").fetchSemanticsNode().boundsInRoot.bottom
        fun bars(status: Int, navigation: Int) {
            val insets = WindowInsetsCompat.Builder()
                .setInsets(WindowInsetsCompat.Type.statusBars(), Insets.of(0, status, 0, 0))
                .setInsets(WindowInsetsCompat.Type.navigationBars(), Insets.of(0, 0, 0, navigation)).build()
            rule.runOnUiThread { ViewCompat.dispatchApplyWindowInsets(rule.activity.window.decorView, insets) }
            rule.waitForIdle()
        }
        bars(0, 0)
        val topWithout = top()
        val gapWithout = gap()
        bars(100, 60)
        assertEquals(topWithout + 100, top(), 1f)
        assertEquals(gapWithout, gap(), 1f)
    }
}
