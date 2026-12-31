package app.caloriecount.domain

import app.caloriecount.data.db.EntrySource
import app.caloriecount.data.db.FoodEntry
import app.caloriecount.data.db.FoodFolder
import app.caloriecount.data.db.FoodTag
import app.caloriecount.data.db.FoodTagGroup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

class ListOrderTest {
    private val date = LocalDate.of(2026, 12, 12)
    private val tags = listOf(FoodTag(1, "a", "Protein", 0), FoodTag(2, "b", "Veg", 1), FoodTag(3, "c", "Snack", 2))

    private fun food(id: Long, name: String = "F$id", kcal: Int = 100, tag: Long? = null, folder: Long? = null, at: Long = id) =
        FoodEntry(id, date, name, kcal, EntrySource.MANUAL, Instant.ofEpochSecond(at), folderId = folder, tagId = tag)

    private fun folder(id: Long, name: String = "Folder $id") = FoodFolder(id, date, name, Instant.EPOCH)
    private fun items(entries: List<FoodEntry>, vararg folders: FoodFolder) = buildDayItems(entries, folders.toList())
    private fun foods(vararg ids: Long) = ids.map { ItemRef.Food(it) }
    private val f = ItemRef::Folder

    @Test fun timeAddedSortsFoldersByEarliestFood() {
        val list = items(listOf(food(1, at = 50), food(2, folder = 7, at = 10), food(3, folder = 7, at = 90), food(4, at = 30)), folder(7))
        assertEquals(listOf(f(7), ItemRef.Food(4), ItemRef.Food(1)), sortedOrder(list, SortBy.TIME_ADDED, tags).top)
    }

    @Test fun categoryFollowsTagOrderUntaggedLast() {
        val list = items(listOf(food(1), food(2, tag = 3), food(3, tag = 1), food(4, tag = 99), food(5, tag = 2)))
        assertEquals(foods(3, 5, 2, 1, 4), sortedOrder(list, SortBy.CATEGORY, tags).top)
    }

    @Test fun categoryFollowsGroupOrderThenOtherThenUntagged() {
        val groups = listOf(FoodTagGroup(1, "Entrees", 1), FoodTagGroup(2, "Beverages", 0))
        val grouped = inShownOrder(listOf(FoodTag(1, "a", "Mine", 0), FoodTag(2, "b", "Rice", 1, 1), FoodTag(3, "c", "Tea", 2, 2)), groups)
        val list = items(listOf(food(1), food(2, tag = 1), food(3, tag = 2), food(4, tag = 3)))
        assertEquals(foods(4, 3, 2, 1), sortedOrder(list, SortBy.CATEGORY, grouped).top)
    }

    @Test fun categoryFolderUsesMajorityTagTieGoesToEarlierTag() {
        val list = items(
            listOf(food(1, tag = 2), food(2, folder = 7, tag = 3), food(3, folder = 7, tag = 3), food(4, folder = 7, tag = 1),
                food(5, folder = 8, tag = 3), food(6, folder = 8, tag = 2)),
            folder(7), folder(8),
        )
        // folder 7 -> Snack(2 of 3), folder 8 -> tie Veg/Snack -> Veg
        assertEquals(listOf(ItemRef.Food(1), f(8), f(7)), sortedOrder(list, SortBy.CATEGORY, tags).top)
        assertEquals(3L, majorityTag(list.filterIsInstance<DayItem.Folder>().first().entries, tags))
        assertEquals(2L, majorityTag(list.filterIsInstance<DayItem.Folder>().last().entries, tags))
    }

    @Test fun categoryFolderWithNoTagsGoesLast() {
        val list = items(listOf(food(1, folder = 7), food(2), food(3, tag = 3)), folder(7))
        assertEquals(listOf(ItemRef.Food(3), f(7), ItemRef.Food(2)), sortedOrder(list, SortBy.CATEGORY, tags).top)
        assertNull(majorityTag(listOf(food(1), food(2, tag = 99)), tags))
    }

    @Test fun caloriesHighestFirstFolderUsesTotal() {
        val list = items(listOf(food(1, kcal = 300), food(2, kcal = 200, folder = 7), food(3, kcal = 250, folder = 7), food(4, kcal = 400)), folder(7))
        assertEquals(listOf(f(7), ItemRef.Food(4), ItemRef.Food(1)), sortedOrder(list, SortBy.CALORIES, tags).top)
    }

    @Test fun nameIgnoresCaseFolderUsesName() {
        val list = items(listOf(food(1, "banana"), food(2, "Cherry"), food(3, "x", folder = 7), food(4, "apple")), folder(7, "Breakfast"))
        assertEquals(listOf(ItemRef.Food(4), ItemRef.Food(1), f(7), ItemRef.Food(2)), sortedOrder(list, SortBy.NAME, tags).top)
    }

    @Test fun sortAlsoSortsInsideFolders() {
        val list = items(listOf(food(1, "b", folder = 7), food(2, "c", folder = 7), food(3, "a", folder = 7)), folder(7))
        assertEquals(mapOf(7L to listOf(3L, 1L, 2L)), sortedOrder(list, SortBy.NAME, tags).inFolders)
        assertEquals(mapOf(7L to listOf(1L, 2L, 3L)), sortedOrder(list, SortBy.TIME_ADDED, tags).inFolders)
    }

    private val base = items(listOf(food(1), food(2, folder = 7), food(3, folder = 7), food(4)), folder(7))
    // top: Food1, Folder7[2,3], Food4

    @Test fun moveFoodWithinMainList() {
        val moved = movedOrder(base, ItemRef.Food(1), InsertPoint(null, 2))!!
        assertEquals(listOf(f(7), ItemRef.Food(4), ItemRef.Food(1)), moved.top)
        assertEquals(mapOf(7L to listOf(2L, 3L)), moved.inFolders)
    }

    @Test fun moveFoodIntoFolderAtIndex() {
        val moved = movedOrder(base, ItemRef.Food(4), InsertPoint(7, 1))!!
        assertEquals(listOf(ItemRef.Food(1), f(7)), moved.top)
        assertEquals(mapOf(7L to listOf(2L, 4L, 3L)), moved.inFolders)
    }

    @Test fun moveFoodOutOfFolderToMainList() {
        val moved = movedOrder(base, ItemRef.Food(2), InsertPoint(null, 1))!!
        assertEquals(listOf(ItemRef.Food(1), ItemRef.Food(2), f(7), ItemRef.Food(4)), moved.top)
        assertEquals(mapOf(7L to listOf(3L)), moved.inFolders)
    }

    @Test fun moveFolderIntoFolderIsNull() {
        val two = items(listOf(food(1, folder = 7), food(2, folder = 8)), folder(7), folder(8))
        assertNull(movedOrder(two, f(7), InsertPoint(8, 0)))
        assertEquals(listOf(f(8), f(7)), movedOrder(two, f(7), InsertPoint(null, 1))!!.top)
    }

    @Test fun moveMissingItemIsNull() {
        assertNull(movedOrder(base, ItemRef.Food(99), InsertPoint(null, 0)))
        assertNull(movedOrder(base, f(99), InsertPoint(null, 0)))
        assertNull(movedOrder(base, ItemRef.Food(1), InsertPoint(99, 0)))
    }
}
