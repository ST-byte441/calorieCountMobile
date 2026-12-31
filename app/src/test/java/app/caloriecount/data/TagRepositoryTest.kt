package app.caloriecount.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.caloriecount.data.db.AppDatabase
import app.caloriecount.data.db.EntrySource
import app.caloriecount.domain.Today
import app.caloriecount.domain.DEFAULT_GROUPS
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate

@RunWith(AndroidJUnit4::class)
class TagRepositoryTest {
    private lateinit var db: AppDatabase
    private lateinit var tags: TagRepository
    private val dec12 = LocalDate.of(2026, 12, 12)

    @Before fun setUp() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), AppDatabase::class.java)
            .allowMainThreadQueries().build()
        tags = TagRepository(db)
    }

    @After fun tearDown() { db.close() }

    private suspend fun names() = tags.observeAll().first().map { it.name }

    @Test fun addRejectsDuplicateIgnoringCase() = runTest {
        assertEquals(TagResult.OK, tags.add("🥤", "Drink"))
        assertEquals(TagResult.DUPLICATE_NAME, tags.add("☕", " drink "))
        assertEquals(TagResult.BLANK_NAME, tags.add("☕", "  "))
        assertEquals(TagResult.BAD_EMOJI, tags.add("abc", "Other"))
        assertEquals(TagResult.OK, tags.add("☕", "Tea"))
        assertEquals(listOf("Drink", "Tea"), names())
    }

    @Test fun deleteUntagsFoods() = runTest {
        tags.add("🥤", "Drink")
        val id = tags.observeAll().first().single().id
        val day = DayRepository(db, Today { dec12 })
        val e = day.addEntries(dec12, listOf(NewEntry("Cola", 100, id)), EntrySource.MANUAL).single()
        tags.delete(id)
        assertEquals(emptyList<String>(), names())
        val after = db.foodDao().byId(e.id)!!
        assertNull(after.tagId)
        assertEquals(dec12, after.date)
        assertEquals("Cola", after.name)
    }

    @Test fun moveByReorders() = runTest {
        listOf("A", "B", "C").forEach { tags.add("🍎", it) }
        val b = tags.observeAll().first()[1].id
        tags.moveBy(b, -1)
        assertEquals(listOf("B", "A", "C"), names())
        tags.moveBy(b, 5) // past the end does nothing wild
        assertEquals(listOf("A", "C", "B"), names())
        tags.moveBy(b, 1)
        assertEquals(listOf("A", "C", "B"), names())
    }

    @Test fun renameKeepsFoodsTagged() = runTest {
        tags.add("🥤", "Drink")
        val id = tags.observeAll().first().single().id
        val e = DayRepository(db, Today { dec12 }).addEntries(dec12, listOf(NewEntry("Cola", 100, id)), EntrySource.MANUAL).single()
        assertEquals(TagResult.OK, tags.update(id, "☕", "Hot drink", null))
        assertEquals(TagResult.OK, tags.update(id, "☕", "HOT DRINK", null)) // own name is not a duplicate
        assertEquals(id, db.foodDao().byId(e.id)!!.tagId)
        assertEquals("HOT DRINK", tags.observeAll().first().single().name)
    }

    private suspend fun group(name: String): Long {
        assertEquals(GroupResult.OK, tags.addGroup(name))
        return tags.observeGroups().first().single { it.name == name }.id
    }

    private suspend fun tagId(name: String) = tags.observeAll().first().single { it.name == name }.id

    /** The tags as "Group: a, b", checking that every position matches its place in the list. */
    private suspend fun shown(): List<String> {
        val list = tags.observeAll().first()
        assertEquals(list.indices.toList(), list.map { it.position })
        val groups = tags.observeGroups().first()
        assertEquals(groups.indices.toList(), groups.map { it.position })
        val blocks = groups.map { it.id to it.name } + (null to "Other")
        val result = blocks.map { (id, name) -> name to list.filter { it.groupId == id }.map { it.name } }
        assertEquals(result.flatMap { it.second }, list.map { it.name })
        return result.filter { it.first != "Other" || it.second.isNotEmpty() }.map { "${it.first}: ${it.second.joinToString()}" }
    }

    @Test fun newTagsGoToTheEndOfTheirGroup() = runTest {
        val a = group("A"); val b = group("B")
        tags.add("🍎", "loose")
        tags.add("🍎", "b1", b); tags.add("🍎", "a1", a); tags.add("🍎", "a2", a)
        assertEquals(listOf("A: a1, a2", "B: b1", "Other: loose"), shown())
    }

    @Test fun movesStayInsideTheGroup() = runTest {
        val a = group("A"); val b = group("B")
        for (n in listOf("a1", "a2", "a3")) tags.add("🍎", n, a)
        tags.add("🍎", "b1", b)
        tags.moveBy(tagId("a3"), 1)
        assertEquals(listOf("A: a1, a2, a3", "B: b1"), shown())
        tags.moveBy(tagId("a3"), -1)
        assertEquals(listOf("A: a1, a3, a2", "B: b1"), shown())
        tags.moveBy(tagId("b1"), -1)
        assertEquals(listOf("A: a1, a3, a2", "B: b1"), shown())
    }

    @Test fun changingGroupMovesToItsEndAndOtherEditsKeepThePlace() = runTest {
        val a = group("A"); val b = group("B")
        for (n in listOf("a1", "a2")) tags.add("🍎", n, a)
        tags.add("🍎", "b1", b)
        assertEquals(TagResult.OK, tags.update(tagId("a1"), "🍌", "renamed", a))
        assertEquals(listOf("A: renamed, a2", "B: b1"), shown())
        tags.update(tagId("renamed"), "🍌", "renamed", b)
        assertEquals(listOf("A: a2", "B: b1, renamed"), shown())
        tags.update(tagId("b1"), "🍌", "b1", null)
        assertEquals(listOf("A: a2", "B: renamed", "Other: b1"), shown())
    }

    @Test fun movingAGroupTakesItsTags() = runTest {
        val a = group("A"); val b = group("B")
        tags.add("🍎", "a1", a); tags.add("🍎", "b1", b); tags.add("🍎", "loose")
        tags.moveGroupBy(b, -1)
        assertEquals(listOf("B: b1", "A: a1", "Other: loose"), shown())
        tags.moveGroupBy(b, -1)
        assertEquals(listOf("B: b1", "A: a1", "Other: loose"), shown())
    }

    @Test fun deletingAGroupKeepsItsTagsAndFoods() = runTest {
        val a = group("A"); val b = group("B")
        tags.add("🍎", "a1", a); tags.add("🍎", "a2", a); tags.add("🍎", "b1", b); tags.add("🍎", "loose")
        val food = DayRepository(db, Today { dec12 }).addEntries(dec12, listOf(NewEntry("Pie", 100, tagId("a1"))), EntrySource.MANUAL).single()
        tags.deleteGroup(a)
        assertEquals(listOf("B: b1", "Other: loose, a1, a2"), shown())
        assertEquals(tagId("a1"), db.foodDao().byId(food.id)!!.tagId)
    }

    @Test fun groupNameRules() = runTest {
        val a = group("A")
        assertEquals(GroupResult.OK, tags.addGroup("  Sides "))
        assertEquals(GroupResult.DUPLICATE_NAME, tags.addGroup("sides"))
        assertEquals(GroupResult.DUPLICATE_NAME, tags.addGroup(" other"))
        assertEquals(GroupResult.BLANK_NAME, tags.addGroup("  "))
        assertEquals(GroupResult.DUPLICATE_NAME, tags.renameGroup(a, "SIDES"))
        assertEquals(GroupResult.DUPLICATE_NAME, tags.renameGroup(a, "Other"))
        assertEquals(GroupResult.BLANK_NAME, tags.renameGroup(a, ""))
        assertEquals(GroupResult.OK, tags.renameGroup(a, "a"))
        assertEquals(listOf("a", "Sides"), tags.observeGroups().first().map { it.name })
    }

    @Test fun savingIntoADeletedGroupGoesToOther() = runTest {
        val a = group("A"); val b = group("B")
        tags.add("🍎", "b1", b)
        tags.deleteGroup(a)
        assertEquals(TagResult.OK, tags.add("🍎", "new", a))
        assertEquals(TagResult.OK, tags.update(tagId("b1"), "🍎", "b1", a))
        assertEquals(listOf("B: ", "Other: new, b1"), shown())
    }

    @Test fun suggestedTagsGoToTheirGroupOrOtherAndOnlyOnce() = runTest {
        group("sides"); group("Mains")
        tags.add("🥟", "pizza")
        val names = setOf("Soup", "Pizza", "Curry", "Not a default")
        repeat(2) { tags.addSuggested(names) }
        assertEquals(listOf("sides: Soup", "Mains: ", "Other: pizza, Curry"), shown())
        tags.addSuggested(DEFAULT_GROUPS.flatMap { it.tags }.map { it.second }.toSet())
        assertTrue(names().size == 30)
    }
}
