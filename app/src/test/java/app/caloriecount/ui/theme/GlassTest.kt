package app.caloriecount.ui.theme

import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PixelMap
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import app.caloriecount.CalorieApp
import app.caloriecount.MainActivity
import app.caloriecount.data.NewEntry
import app.caloriecount.data.db.EntrySource
import app.caloriecount.ui.nav.AppNav
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate

@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h900dp-xhdpi")
class GlassTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    private fun show(vararg foods: String) {
        rule.runOnUiThread { rule.activity.setContent { CalorieTheme(GlassTheme) { AppNav() } } }
        val days = (rule.activity.application as CalorieApp).container.days
        runBlocking(Dispatchers.IO) { days.addEntries(LocalDate.now(), foods.map { NewEntry(it, 100) }, EntrySource.MANUAL) }
        foods.forEach { rule.waitUntilExactlyOneExists(hasText(it) and hasClickAction(), 10_000) }
        rule.waitForIdle()
    }

    private fun row(name: String): Rect = rule.onNode(hasText(name) and hasClickAction()).fetchSemanticsNode().boundsInRoot
    private fun pixels(): PixelMap = rule.onRoot().captureToImage().toPixelMap()
    private fun dp(n: Int) = with(rule.density) { n.dp.toPx() }

    @Test fun panelsHaveABrightRimAndClearMiddle() {
        show("Coffee")
        val card = row("Coffee")
        val p = pixels()
        val x = (card.left + card.width * 0.72f).toInt()
        val middle = p[x, (card.bottom - dp(28)).toInt()].luminance()
        val rim = p[x, card.top.toInt() + 1].luminance()
        val beside = p[(card.left - dp(14)).toInt(), card.center.y.toInt()].luminance()
        assertTrue("rim $rim", rim >= 0.95f)
        assertTrue("middle $middle is clearer than the rim $rim", middle < rim - 0.03f)
        assertTrue("middle $middle is lighter than beside it $beside", middle > beside)
    }

    /** The fill is see-through, so a shadow drawn under it would show as grey. */
    @Test fun shadowStaysOutsideThePanel() {
        rule.runOnUiThread {
            rule.activity.setContent {
                val plain = GlassTheme.copy(style = GlassTheme.style.copy(background = Background(Color(0xFFDFE0FE))))
                CalorieTheme(plain) { Box(Modifier.fillMaxSize().padding(40.dp)) { Box(Modifier.size(200.dp).panel(MaterialTheme.shapes.large, Fill(Color.Red))) } }
            }
        }
        rule.waitForIdle()
        val p = pixels()
        val bare = p[p.width - 4, p.height - 4].luminance()
        assertTrue("the middle isn't darker than the background", p[dp(140).toInt(), dp(140).toInt()].luminance() >= bare)
        assertTrue("there is a shadow below it", p[dp(140).toInt(), dp(246).toInt()].luminance() < bare - 0.01f)
    }

    /** An ordinary fade draws the row in a box of its own size, which cuts its shadow off in a straight line. */
    @Test fun fadedRowKeepsItsShadow() {
        show()
        val empty = pixels() // the bare background
        show("Salad", "Egg")
        val egg = row("Egg")
        val cardRight = rule.onRoot().fetchSemanticsNode().boundsInRoot.right - dp(20)
        val x = (cardRight + dp(2)).toInt()
        val y = (egg.center.y).toInt()
        val from = rule.onNodeWithContentDescription("Reorder or group Egg").fetchSemanticsNode().boundsInRoot.center
        rule.onRoot().performTouchInput { down(from); repeat(5) { moveBy(Offset(0f, -dp(30))) } }
        rule.waitForIdle()
        val p = pixels()
        val bare = empty[x, y].luminance()
        assertTrue("shadow ${p[x, y].luminance()} beside the faded card, bare $bare", p[x, y].luminance() < bare - 0.004f)
        rule.onRoot().performTouchInput { cancel() }
    }

    /** The bar with the date ends 8.dp below its arrows. */
    @Test fun arrowShadowFitsItsBar() {
        show("Coffee")
        val arrow = rule.onNodeWithContentDescription("Previous day").fetchSemanticsNode().boundsInRoot
        val p = pixels()
        val x = arrow.center.x.toInt()
        val edge = (arrow.bottom + dp(8)).toInt()
        val step = kotlin.math.abs(p[x, edge - 1].luminance() - p[x, edge + 1].luminance())
        assertTrue("a step of $step where the bar ends", step < 0.03f)
        assertTrue("there is a shadow", p[x, (arrow.bottom + dp(2)).toInt()].luminance() < p[x, edge + 4].luminance() - 0.01f)
    }

    @Test fun draggedCardIsSolid() {
        show("Salad", "Egg")
        val from = rule.onNodeWithContentDescription("Reorder or group Egg").fetchSemanticsNode().boundsInRoot.center
        val salad = rule.onNode(hasText("Salad") and !hasClickAction(), useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        // The card is drawn 56 dp above the finger, 48 dp tall, so this puts its middle on Salad's name.
        val to = Offset(from.x, salad.center.y + dp(32))
        rule.onRoot().performTouchInput { down(from); repeat(5) { moveBy((to - from) / 5f) } }
        rule.waitForIdle()
        val p = pixels()
        val y = salad.center.y.toInt()
        val overName = (salad.left.toInt()..(salad.left + dp(34)).toInt()).map { p[it, y] }.toSet()
        val empty = p[p.width / 2, y]
        assertEquals("Salad's name shows through the dragged card", setOf(empty), overName)
        rule.onRoot().performTouchInput { cancel() }
    }

    @Test fun caloriesDontTouchTheCardsEdge() {
        show("Coffee")
        val calories = rule.onAllNodes(hasText("100 Cal"), useUnmergedTree = true).fetchSemanticsNodes().map { it.boundsInRoot }
            .single { it.center.y in row("Coffee").top..row("Coffee").bottom }
        val cardsEdge = rule.onRoot().fetchSemanticsNode().boundsInRoot.right - dp(20)
        assertTrue("${calories.right} of $cardsEdge", calories.right <= cardsEdge - dp(8))
    }

    /** The sky stops at the bar, so the bar has to show the sky's color around its rounded corners. */
    @Test fun barSitsOnTheWeightSky() {
        show("Coffee")
        rule.onNode(hasText("Weight") and hasClickAction()).performClick()
        rule.waitForIdle()
        rule.mainClock.advanceTimeBy(2_000)
        val bar = rule.onNode(hasText("Weight") and hasClickAction()).fetchSemanticsNode().boundsInRoot
        val bottoms = GlassTheme.style.weight.skies.values.map { it.bottom }
        val corner = pixels()[0, (bar.top - dp(9)).toInt()]
        // The bar's shadow falls here too, so the color is close rather than equal.
        assertTrue("$corner", bottoms.any { kotlin.math.abs(it.red - corner.red) + kotlin.math.abs(it.green - corner.green) + kotlin.math.abs(it.blue - corner.blue) < 0.12f })
    }

    @Test fun textOnGlassIsReadable() {
        val r = Readable()
        val c = GlassTheme.colors
        val glass = GlassTheme.style.glass!!
        for (backdrop in GlassTheme.backdrops) {
            val clearest = glass.clear.compositeOver(backdrop)
            for (on in listOf(clearest, glass.patch.compositeOver(clearest), glass.folderTint.copy(alpha = glass.clear.alpha).compositeOver(backdrop))) {
                r.check("text on $on", c.onSurface, on)
                r.check("secondary text on $on", c.onSurfaceVariant, on)
                r.check("accent on $on", c.primary, on)
            }
        }
        r.assertAll()
    }

    @Test fun otherThemesHaveNoGlass() {
        rule.runOnUiThread {
            rule.activity.setContent { CalorieTheme(LightTheme) { Box(Modifier.size(100.dp).panel(MaterialTheme.shapes.medium, Fill(Color.Green))) } }
        }
        rule.waitForIdle()
        val p = pixels()
        assertEquals(Color.Green, p[dp(50).toInt(), 0])
        assertEquals(Color.Green, p[dp(50).toInt(), dp(50).toInt()])
        assertEquals(LightTheme.style.background.base, p[dp(50).toInt(), dp(104).toInt()])
    }
}
