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

/**
 * Puts each folder where its first food is; [entries] must be in the order they were logged.
 * A food whose folder is missing is shown on its own, so no food is ever hidden.
 */
fun buildDayItems(entries: List<FoodEntry>, folders: List<FoodFolder>): List<DayItem> {
    val byId = folders.associateBy { it.id }
    val contents = entries.filter { it.folderId in byId }.groupBy { it.folderId }
    return entries.mapNotNull { entry ->
        val folder = byId[entry.folderId] ?: return@mapNotNull DayItem.Food(entry)
        val foods = contents.getValue(entry.folderId)
        if (foods.first() === entry) DayItem.Folder(folder, foods) else null
    }
}
