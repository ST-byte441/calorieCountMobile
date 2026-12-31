package app.caloriecount.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.TouchInjectionScope
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasStateDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isPopup
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.text.TextLayoutResult
import app.caloriecount.CalorieApp
import app.caloriecount.MainActivity
import app.caloriecount.data.NewEntry
import app.caloriecount.data.TagRepository
import app.caloriecount.data.db.EntrySource
import app.caloriecount.settings.Handedness
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h900dp-xhdpi")
class TagGroupUiTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    private val container get() = (rule.activity.application as CalorieApp).container
    private fun <T> tags(block: suspend TagRepository.() -> T): T {
        val repo = container.tags
        return runBlocking(Dispatchers.IO) { repo.block() }
    }

    private fun await(text: String) = rule.waitUntilExactlyOneExists(hasText(text), 10_000)
    private fun tap(text: String) = rule.onNode(hasText(text) and hasClickAction()).performClick()
    private fun list() = rule.onNode(hasScrollToNodeAction())

    private fun openTags() {
        tap("Settings")
        rule.onNode(hasText("Manage tags") and hasClickAction()).performScrollTo().performClick()
        await("Add group")
    }

    private fun listTap(text: String) {
        list().performScrollToNode(hasText(text))
        tap(text)
    }

    private fun heading(name: String) = rule.onNode(hasText(name) and hasStateDescription("Open") or (hasText(name) and hasStateDescription("Closed")))

    /** Opens or closes a group by its heading. */
    private fun fold(name: String) {
        list().performScrollToNode(hasText(name) and hasClickAction())
        heading(name).performClick()
    }

    private fun window() = rule.onNode(isRoot() and hasAnyDescendant(hasText("Add group")))
    private fun touch(block: TouchInjectionScope.() -> Unit) = window().performTouchInput(block)
    private fun handle(name: String) = rule.onNodeWithContentDescription("Reorder $name").fetchSemanticsNode().boundsInRoot.center
    private fun row(text: String): Rect = rule.onNode(hasText(text) and hasClickAction()).fetchSemanticsNode().boundsInRoot
    private fun above(text: String) = row(text).let { Offset(it.center.x, it.top + 6f) }
    private fun below(text: String) = row(text).let { Offset(it.center.x, it.bottom - 6f) }

    /** [handle] is a tag's name, or "group" and a group's. */
    private fun drag(handle: String, to: Offset) {
        val from = handle(handle)
        touch { down(from); repeat(5) { moveBy((to - from) / 5f) }; up() }
        rule.waitForIdle()
    }

    private fun options(group: String, action: String) {
        list().performScrollToNode(hasContentDescription("Options for $group"))
        rule.onNodeWithContentDescription("Options for $group").performClick()
        rule.onNode(hasText(action) and hasClickAction() and hasAnyAncestor(isPopup())).performClick()
    }

    /** Waits until each group and Other holds these tags, as "Name: tag, tag". Empty ones are left out. */
    private fun awaitGroups(vararg expected: String) {
        fun now() = tags {
            val all = observeAll().first()
            (observeGroups().first().map { it.id to it.name } + (null to "Other"))
                .map { (id, name) -> name to all.filter { it.groupId == id } }.filter { it.second.isNotEmpty() }
                .map { (name, l) -> "$name: ${l.joinToString { it.name }}" }
        }
        runCatching { rule.waitUntil(5_000) { now() == expected.toList() } }
        assertEquals(expected.toList(), now())
    }

    /** Two small groups and one loose tag instead of the defaults. */
    private fun small() = tags {
        observeAll().first().forEach { delete(it.id) }
        observeGroups().first().forEach { deleteGroup(it.id) }
        addGroup("Mains"); addGroup("Sides")
        val (mains, sides) = observeGroups().first().map { it.id }
        add("🍚", "Rice", mains); add("🍲", "Soup", sides); add("🥟", "Pizza")
    }

    /** The settings file outlives each test. */
    @After fun backToRightHanded() {
        val settings = container.settings
        runBlocking(Dispatchers.IO) { settings.setHandedness(Handedness.RIGHT) }
    }

    @Test fun groupsStartClosedAndFold() {
        small(); openTags()
        rule.onNode(hasText("🍚 Rice")).assertDoesNotExist()
        rule.onNode(hasText("🥟 Pizza")).assertDoesNotExist()
        fold("Mains")
        await("🍚 Rice")
        rule.onNode(hasText("🍲 Soup")).assertDoesNotExist()
        fold("Mains")
        rule.waitUntilDoesNotExist(hasText("🍚 Rice"), 5_000)
        fold("Other")
        await("🥟 Pizza")
        rule.onNodeWithContentDescription("Close").performClick()
        rule.waitUntilDoesNotExist(hasText("Add group"), 5_000)
        openTags()
        rule.onNode(hasText("🥟 Pizza")).assertDoesNotExist()
    }

    @Test fun headingsShowTheirCount() {
        small()
        tags { addGroup("Empty"); add("🍝", "Pasta", observeGroups().first()[0].id); Unit }
        openTags()
        rule.onNode(hasText("Mains") and hasText("2 tags")).assertIsDisplayed()
        rule.onNode(hasText("Sides") and hasText("1 tag")).assertIsDisplayed()
        rule.onNode(hasText("Empty") and hasText("No tags")).assertIsDisplayed()
    }

    @Test fun dragReordersTagsInTheirGroup() {
        small()
        tags { val mains = observeGroups().first()[0].id; add("🍝", "Pasta", mains); add("🍔", "Burger", mains) }
        openTags(); fold("Mains")
        drag("Rice", below("🍔 Burger"))
        awaitGroups("Mains: Pasta, Burger, Rice", "Sides: Soup", "Other: Pizza")
        rule.waitForIdle()
        drag("Rice", above("🍔 Burger"))
        awaitGroups("Mains: Pasta, Rice, Burger", "Sides: Soup", "Other: Pizza")
    }

    @Test fun dragNeverMovesATagToAnotherGroup() {
        small(); openTags(); fold("Mains"); fold("Sides"); fold("Other")
        for (to in listOf(above("🍲 Soup"), below("🍲 Soup"), below("🥟 Pizza"), row("Sides").center, Offset(300f, 5f))) drag("Rice", to)
        awaitGroups("Mains: Rice", "Sides: Soup", "Other: Pizza")
        rule.onNode(hasText("Edit tag")).assertDoesNotExist()
    }

    @Test fun dragReordersClosedGroups() {
        small(); openTags()
        drag("group Sides", above("Mains"))
        awaitGroups("Sides: Soup", "Mains: Rice", "Other: Pizza")
        rule.waitForIdle()
        drag("group Sides", below("Other")) // Other stays last
        awaitGroups("Mains: Rice", "Sides: Soup", "Other: Pizza")
    }

    @Test fun dragMovesAGroupPastAWholeOpenGroup() {
        small(); openTags(); fold("Mains"); fold("Sides")
        drag("group Sides", above("🍚 Rice"))
        awaitGroups("Sides: Soup", "Mains: Rice", "Other: Pizza")
    }

    private fun awaitGroupOrder(vararg names: String) {
        rule.waitUntil(5_000) { tags { observeGroups().first().map { it.name } } == names.toList() }
        rule.waitForIdle()
    }

    /** The list is longer than the screen here, and would otherwise follow the row that was at the top. */
    @Test fun droppedAtTheTopStaysInView() {
        openTags(); fold("Entrees")
        list().performScrollToNode(hasContentDescription("Reorder group Sides"))
        val from = handle("group Sides")
        touch { down(from); repeat(5) { moveBy(Offset(0f, (list().fetchSemanticsNode().boundsInRoot.top + 10f - from.y) / 5f)) } }
        rule.waitForIdle()
        rule.mainClock.advanceTimeBy(6_000)
        rule.waitForIdle()
        touch { up() }
        awaitGroupOrder("Sides", "Entrees", "Snacks", "Desserts", "Beverages")
        rule.onNode(hasText("Sides") and hasClickAction()).assertIsDisplayed()
    }

    @Test fun movingTheTopGroupDownShowsWhatTookItsPlace() {
        openTags(); fold("Entrees")
        val from = handle("group Entrees")
        list().performScrollToNode(hasText("Entrees"))
        // To the bottom edge, where the list scrolls on past the open group to the end.
        touch { down(from); repeat(5) { moveBy(Offset(0f, (list().fetchSemanticsNode().boundsInRoot.bottom - 10f - from.y) / 5f)) } }
        rule.waitForIdle()
        rule.mainClock.advanceTimeBy(6_000)
        rule.waitForIdle()
        touch { up() }
        awaitGroupOrder("Sides", "Snacks", "Desserts", "Beverages", "Entrees")
        rule.onNode(hasText("Entrees") and hasClickAction()).assertIsDisplayed()
    }

    @Test fun tagDroppedFirstInALongListStaysInView() {
        tags { observeGroups().first().forEach { deleteGroup(it.id) } }
        openTags()
        val first = tags { observeAll().first().first() }
        val third = tags { observeAll().first()[2] }
        drag(third.name, above("${first.emoji} ${first.name}"))
        rule.waitUntil(5_000) { tags { observeAll().first().first().id } == third.id }
        rule.waitForIdle()
        rule.onNode(hasText("${third.emoji} ${third.name}")).assertIsDisplayed()
    }

    @Test fun dragToTheEdgeScrolls() {
        openTags(); fold("Entrees"); fold("Sides")
        list().performScrollToNode(hasText("🍚 Rice"))
        val from = handle("Rice")
        val bottom = list().fetchSemanticsNode().boundsInRoot.bottom - 10f
        touch { down(from); repeat(5) { moveBy(Offset(0f, (bottom - from.y) / 5f)) } }
        rule.waitForIdle()
        rule.mainClock.advanceTimeBy(6_000)
        rule.onNode(hasText("🥔 Potatoes")).assertIsDisplayed()
        touch { cancel() }
        val names = tags { observeAll().first().take(2).map { it.name } }
        assertEquals(listOf("Rice", "Noodles"), names)
    }

    @Test fun touchingAHandleChangesNothing() {
        small(); openTags(); fold("Mains")
        for (h in listOf("Rice", "group Sides")) { val at = handle(h); touch { down(at); up() } }
        rule.waitForIdle()
        awaitGroups("Mains: Rice", "Sides: Soup", "Other: Pizza")
        rule.onNode(hasText("Edit tag")).assertDoesNotExist()
        rule.onNode(hasText("🍲 Soup")).assertDoesNotExist()
    }

    @Test fun swipingFromATagScrolls() {
        openTags(); fold("Entrees"); fold("Sides")
        val before = tags { observeAll().first() }
        val from = row("🥗 Vegetables").center
        touch { down(from); repeat(10) { moveBy(Offset(0f, -60f)) }; up() }
        rule.waitForIdle()
        rule.onNode(hasText("🍚 Rice")).assertIsNotDisplayed()
        assertEquals(before, tags { observeAll().first() })
    }

    @Test fun changingTheGroupOpensTheNewOne() {
        small(); openTags(); fold("Other")
        listTap("🥟 Pizza")
        await("Edit tag")
        rule.onNode(hasText("Group") and hasText("Other")).performClick()
        rule.onNode(hasText("Mains") and hasClickAction() and hasAnyAncestor(isPopup())).performClick()
        tap("Save")
        await("+ Add to Mains")
        rule.onNode(hasText("🥟 Pizza")).assertIsDisplayed()
    }

    @Test fun deletingAGroupLeavesOtherClosed() {
        small(); openTags()
        options("Sides", "Delete")
        await("Delete Sides?")
        rule.onNode(hasText("Delete") and hasClickAction() and hasAnyAncestor(isDialog()) and
            !hasAnyAncestor(hasScrollToNodeAction())).performClick()
        rule.waitUntilExactlyOneExists(hasText("Other") and hasText("2 tags"), 5_000)
        rule.waitForIdle()
        rule.onNode(hasText("🍲 Soup")).assertDoesNotExist()
    }

    @Test fun leftHandedPutsTheHandlesOnTheRight() {
        small(); openTags(); fold("Mains")
        assertTrue(handle("Rice").x < row("🍚 Rice").center.x && handle("group Mains").x < row("Mains").left)
        val settings = container.settings
        runBlocking(Dispatchers.IO) { settings.setHandedness(Handedness.LEFT) }
        rule.waitUntil(5_000) { handle("Rice").x > row("🍚 Rice").center.x }
        assertTrue(handle("group Mains").x > row("Mains").right)
    }

    @Test fun screenReadersCanMoveTagsAndGroups() {
        small()
        tags { add("🍝", "Pasta", observeGroups().first()[0].id); Unit }
        openTags(); fold("Mains")
        fun act(text: String, label: String) = rule.onNode(hasText(text) and hasClickAction()).fetchSemanticsNode()
            .config[SemanticsActions.CustomActions].single { it.label == label }.action()
        rule.runOnUiThread { act("🍚 Rice", "Move down") }
        awaitGroups("Mains: Pasta, Rice", "Sides: Soup", "Other: Pizza")
        rule.runOnUiThread { act("Sides", "Move up") }
        awaitGroups("Sides: Soup", "Mains: Pasta, Rice", "Other: Pizza")
        assertTrue(rule.onNode(hasText("Other") and hasClickAction()).fetchSemanticsNode().config.getOrNull(SemanticsActions.CustomActions).isNullOrEmpty())
    }

    @Test fun addToGroupOpensOnThatGroup() {
        small(); openTags(); fold("Sides")
        listTap("+ Add to Sides")
        await("Add tag")
        rule.onNode(hasText("Group") and hasText("Sides")).assertExists()
        rule.onNode(hasText("Or use another emoji from your keyboard") and hasSetTextAction()).performTextInput("🥗")
        rule.onNode(hasText("Name") and hasSetTextAction()).performTextInput("Slaw")
        tap("Save")
        awaitGroups("Mains: Rice", "Sides: Soup, Slaw", "Other: Pizza")
        await("🥗 Slaw")
    }

    @Test fun editorChangesTheGroup() {
        small(); openTags(); fold("Other")
        listTap("🥟 Pizza")
        await("Edit tag")
        rule.onNode(hasText("Group") and hasText("Other")).performClick()
        rule.onNode(hasText("Mains") and hasClickAction() and hasAnyAncestor(isPopup())).performClick()
        tap("Save")
        awaitGroups("Mains: Rice, Pizza", "Sides: Soup")
    }

    @Test fun groupsCanBeAddedRenamedMovedAndDeleted() {
        small(); openTags()
        tap("Add group")
        rule.onNode(hasText("Name") and hasSetTextAction()).performTextInput("sides")
        tap("Save")
        await("You already have a group with that name.")
        rule.onNode(hasText("Name") and hasSetTextAction()).performTextReplacement("Breakfast")
        tap("Save")
        await("Breakfast")
        options("Sides", "Rename")
        rule.onNode(hasText("Name") and hasSetTextAction()).performTextReplacement("Extras")
        tap("Save")
        await("Extras")
        drag("group Extras", above("Mains"))
        awaitGroups("Extras: Soup", "Mains: Rice", "Other: Pizza")
        rule.waitForIdle()
        options("Extras", "Delete")
        await("Delete Extras?")
        await("Its tags will move to Other")
        rule.onNode(hasText("Delete") and hasClickAction() and hasAnyAncestor(isDialog()) and
            !hasAnyAncestor(hasScrollToNodeAction())).performClick()
        awaitGroups("Mains: Rice", "Other: Pizza, Soup")
    }

    @Test fun suggestedTagsAddOnlyTheTickedOnes() {
        small(); openTags()
        tap("Add suggested tags")
        await("🍝 Pasta")
        rule.onNode(hasText("🍕 Pizza")).assertDoesNotExist() // there is already a Pizza
        rule.onNode(hasText("🍝 Pasta") and isToggleable()).assertIsOff()
        rule.onNode(hasText("Add") and hasClickAction()).assertIsNotEnabled()
        val dialogList = rule.onNode(hasScrollToNodeAction() and hasAnyDescendant(isToggleable()))
        dialogList.performScrollToNode(hasText("🍟 Fries"))
        tap("🍟 Fries")
        tap("Add")
        awaitGroups("Mains: Rice", "Sides: Soup, Fries", "Other: Pizza")
        await("🍟 Fries") // its group was closed
    }

    @Test fun suggestedTagsHiddenWhenNoneAreMissing() {
        openTags()
        rule.onNode(hasText("Add suggested tags")).assertDoesNotExist()
    }

    @Test fun withoutGroupsAddTagIsBack() {
        tags { observeGroups().first().forEach { deleteGroup(it.id) } }
        openTags()
        tap("Add tag")
        rule.onNode(hasText("Name") and hasSetTextAction()).performTextInput("Dumplings")
        rule.onNodeWithContentDescription("Emoji 🍜").performClick()
        tap("Save")
        await("🍜 Dumplings") // scrolled to, past 30 others
    }

    @Config(qualifiers = "w320dp-h640dp-xhdpi", fontScale = 1.5f)
    @Test fun controlsFitOnANarrowPhoneWithLargeText() {
        small()
        tags { add("🍫", "Chocolate & candy from the corner shop", observeGroups().first()[1].id); Unit }
        openTags(); fold("Sides")
        val name = "Chocolate & candy from the corner shop"
        list().performScrollToNode(hasText("🍫 $name"))
        for (d in listOf("Reorder $name", "Delete $name")) rule.onNodeWithContentDescription(d).assertIsDisplayed()
        val screen = rule.activity.resources.displayMetrics.widthPixels
        val delete = rule.onNodeWithContentDescription("Delete $name").fetchSemanticsNode().boundsInWindow
        assert(delete.right <= screen && delete.width > 0) { "$delete outside $screen" }
        rule.onNode(hasText("🍫 $name") and hasClickAction()).performTouchInput { click(Offset(centerX, 40f)) }
        await("Edit tag")
        for (t in listOf("Name", "Group", "Or use another emoji from your keyboard", "Save")) {
            rule.onNode(hasText(t) and hasClickAction()).assertIsDisplayed()
        }
    }

    @Config(qualifiers = "w320dp-h640dp-xhdpi", fontScale = 1.5f)
    @Test fun largeTextDoesNotSplitWords() {
        openTags(); fold("Entrees")
        for (text in listOf("🥗 Vegetables", "Beverages")) {
            list().performScrollToNode(hasText(text))
            val layouts = mutableListOf<TextLayoutResult>()
            rule.onNode(hasText(text), useUnmergedTree = true).performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
            assertEquals(text, 1, layouts.single().lineCount)
        }
    }

    @Test fun foodPickerShowsGroupHeadings() {
        small()
        tags { addGroup("Empty"); Unit }
        val days = container.days
        runBlocking(Dispatchers.IO) { days.addEntries(LocalDate.now(), listOf(NewEntry("Stew", 190)), EntrySource.MANUAL) }
        await("Stew")
        tap("Stew")
        await("Edit entry")
        tap("None")
        val shown = listOf("Mains", "🍚 Rice", "Sides", "🍲 Soup", "Other", "🥟 Pizza")
        val tops = shown.map { rule.onNode(hasText(it) and hasAnyAncestor(isPopup())).fetchSemanticsNode().boundsInWindow.top }
        assertEquals(tops.sorted(), tops)
        rule.onNode(hasText("Sides") and hasClickAction()).assertDoesNotExist()
        rule.onNode(hasText("Empty")).assertDoesNotExist()
        tap("🍲 Soup")
        tap("Save")
        rule.waitUntilExactlyOneExists(hasText("🍲") and hasText("Stew") and hasClickAction(), 10_000)
    }
}
