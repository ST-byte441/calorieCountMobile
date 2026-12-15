package app.caloriecount.domain

import app.caloriecount.data.db.EntrySource
import app.caloriecount.data.db.FoodEntry
import app.caloriecount.data.db.FoodFolder
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

class DayItemsTest {
    private val date = LocalDate.of(2026, 12, 12)
    private var nextId = 1L

    private fun food(name: String, folderId: Long? = null, calories: Int = 100) =
        FoodEntry(nextId++, date, name, calories, EntrySource.MANUAL, Instant.EPOCH, folderId = folderId)

    private fun folder(id: Long, name: String = "Dinner") = FoodFolder(id, date, name, Instant.EPOCH)

    @Test fun foodsWithoutFoldersKeepTheirOrder() {
        val foods = listOf(food("Tea"), food("Coffee"))
        assertEquals(foods.map { DayItem.Food(it) }, buildDayItems(foods, emptyList()))
    }

    @Test fun folderSitsWhereItsFirstFoodWas() {
        val coffee = food("Coffee"); val ribeye = food("Ribeye", 1); val tea = food("Tea"); val salad = food("Salad", 1)
        assertEquals(
            listOf(DayItem.Food(coffee), DayItem.Folder(folder(1), listOf(ribeye, salad)), DayItem.Food(tea)),
            buildDayItems(listOf(coffee, ribeye, tea, salad), listOf(folder(1))),
        )
    }

    @Test fun totalIsTheSumOfItsFoods() {
        val foods = listOf(food("Ribeye", 1, 850), food("Mash", 1, 380), food("Salad", 1, 200))
        assertEquals(1430, (buildDayItems(foods, listOf(folder(1))).single() as DayItem.Folder).total)
    }

    @Test fun sameNameFoldersStaySeparate() {
        val a = food("Chips", 1); val b = food("Nuts", 2)
        assertEquals(
            listOf(DayItem.Folder(folder(1, "Snacks"), listOf(a)), DayItem.Folder(folder(2, "Snacks"), listOf(b))),
            buildDayItems(listOf(a, b), listOf(folder(2, "Snacks"), folder(1, "Snacks"))),
        )
    }

    @Test fun unknownFolderShowsFoodLoose() {
        val a = food("Chips", 9)
        assertEquals(listOf(DayItem.Food(a)), buildDayItems(listOf(a), listOf(folder(1))))
    }

    @Test fun emptyFolderIsLeftOut() = assertEquals(emptyList<DayItem>(), buildDayItems(emptyList(), listOf(folder(1))))

    private fun at(id: Long, position: Int, seconds: Long, folderId: Long? = null) =
        FoodEntry(id, date, "F$id", 100, EntrySource.MANUAL, Instant.ofEpochSecond(seconds), folderId = folderId, position = position)

    @Test fun ordersByPositionThenTime() {
        val a = at(1, 2, 1); val b = at(2, 0, 5); val c = at(3, 0, 3)
        assertEquals(listOf(c, b, a).map { DayItem.Food(it) }, buildDayItems(listOf(a, b, c), emptyList()))
    }

    @Test fun duplicatePositionsBreakByCreatedAtThenId() {
        val a = at(3, 0, 1); val b = at(1, 0, 2); val c = at(2, 0, 2)
        assertEquals(listOf(a, b, c).map { DayItem.Food(it) }, buildDayItems(listOf(c, b, a), emptyList()))
    }

    @Test fun folderFoodsOrderedByPosition() {
        val a = at(1, 1, 1, 7); val b = at(2, 0, 2, 7)
        val items = buildDayItems(listOf(a, b), listOf(folder(7)))
        assertEquals(listOf(b, a), (items.single() as DayItem.Folder).entries)
    }
}
