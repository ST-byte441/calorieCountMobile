package app.caloriecount.ui.settings

import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import app.caloriecount.MainActivity
import app.caloriecount.data.BodyState
import app.caloriecount.ui.theme.CalorieTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h900dp-xhdpi")
class SuggestedGoalSectionTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    /** Otherwise the settings below would jump just after the screen opens. */
    @Test fun keepsItsPlaceWhileLoading() {
        var state by mutableStateOf<BodyState?>(null)
        rule.runOnUiThread {
            rule.activity.setContent {
                CalorieTheme { Column { SuggestedGoalSection(state, 2000, onUse = {}, onOpenDetails = {}); Text("Below") } }
            }
        }
        fun top() = rule.onNodeWithText("Below").fetchSemanticsNode().boundsInRoot.top
        rule.onNodeWithText("Suggest a goal").assertDoesNotExist()
        val loading = top()
        rule.runOnUiThread { state = BodyState(null, null, null) }
        rule.onNodeWithText("Suggest a goal").assertExists()
        assertEquals(top(), loading)
    }
}
