package app.caloriecount.domain

import app.caloriecount.data.db.FoodEntry
import app.caloriecount.data.db.FoodFolder

/** One row of a day's list: a food on its own, or a folder with its foods. */
sealed interface DayItem {
    data class Food(val entry: FoodEntry) : DayItem
    data class Folder(val folder: FoodFolder, val entries: List<FoodEntry>) : DayItem {
        val total: Int get() = entries.sumOf { it.calories }
    }
}

private val entryOrder = compareBy<FoodEntry>({ it.position }, { it.createdAt }, { it.id })
private val timeAdded = compareBy<FoodEntry>({ it.createdAt }, { it.id })

/**
 * Orders the main list by position, then time added. A folder uses its own position and its earliest food's time;
 * the foods in it go by position, then time added. A food whose folder is missing is shown on its own, so no food is ever hidden.
 */
fun buildDayItems(entries: List<FoodEntry>, folders: List<FoodFolder>): List<DayItem> {
    val byId = folders.associateBy { it.id }
    val contents = entries.filter { it.folderId in byId }.groupBy { it.folderId }
    class Row(val item: DayItem, val position: Int, val first: FoodEntry)
    val rows = entries.filter { it.folderId !in byId }.map { Row(DayItem.Food(it), it.position, it) } +
        contents.entries.map { (id, foods) ->
            id!!
            Row(DayItem.Folder(byId.getValue(id), foods.sortedWith(entryOrder)), byId.getValue(id).position, foods.minWith(timeAdded))
        }
    return rows.sortedWith(compareBy<Row>({ it.position }, { it.first.createdAt }, { it.first.id })).map { it.item }
}
