package app.caloriecount.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isPopup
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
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

    @Test fun addToGroupOpensOnThatGroup() {
        small(); openTags()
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
        small(); openTags()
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
        await("+ Add to Breakfast")
        options("Sides", "Rename")
        rule.onNode(hasText("Name") and hasSetTextAction()).performTextReplacement("Extras")
        tap("Save")
        await("+ Add to Extras")
        rule.onNodeWithContentDescription("Move group Extras up").performClick()
        awaitGroups("Extras: Soup", "Mains: Rice", "Other: Pizza")
        rule.waitForIdle()
        rule.onNodeWithContentDescription("Move group Extras up").assertIsNotEnabled()
        options("Extras", "Delete")
        await("Delete Extras?")
        await("Its tags will move to Other")
        rule.onNode(hasText("Delete") and hasClickAction() and hasAnyAncestor(isDialog()) and
            !hasAnyAncestor(hasScrollToNodeAction())).performClick()
        awaitGroups("Mains: Rice", "Other: Pizza, Soup")
    }

    @Test fun arrowsStopAtTheGroupsEnds() {
        small(); openTags()
        list().performScrollToNode(hasContentDescription("Move Soup up"))
        rule.onNodeWithContentDescription("Move Soup up").assertIsNotEnabled()
        rule.onNodeWithContentDescription("Move Soup down").assertIsNotEnabled()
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
        openTags()
        val name = "Chocolate & candy from the corner shop"
        list().performScrollToNode(hasText("🍫 $name"))
        for (d in listOf("Move $name up", "Move $name down", "Delete $name")) rule.onNodeWithContentDescription(d).assertIsDisplayed()
        val screen = rule.activity.resources.displayMetrics.widthPixels
        val delete = rule.onNodeWithContentDescription("Delete $name").fetchSemanticsNode().boundsInWindow
        assert(delete.right <= screen && delete.width > 0) { "$delete outside $screen" }
        // On the name: the middle of the row is an arrow here.
        rule.onNode(hasText("🍫 $name") and hasClickAction()).performTouchInput { click(centerLeft + Offset(40f, 0f)) }
        await("Edit tag")
        for (t in listOf("Name", "Group", "Or use another emoji from your keyboard", "Save")) {
            rule.onNode(hasText(t) and hasClickAction()).assertIsDisplayed()
        }
    }

    @Config(qualifiers = "w320dp-h640dp-xhdpi", fontScale = 1.5f)
    @Test fun largeTextDoesNotSplitWords() {
        openTags()
        list().performScrollToNode(hasText("🥗 Vegetables"))
        val layouts = mutableListOf<TextLayoutResult>()
        rule.onNode(hasText("🥗 Vegetables"), useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        assertEquals(1, layouts.single().lineCount)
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
