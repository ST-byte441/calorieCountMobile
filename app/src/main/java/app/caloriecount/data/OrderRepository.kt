package app.caloriecount.data

import androidx.room.withTransaction
import app.caloriecount.data.db.AppDatabase
import app.caloriecount.data.db.FoodEntry
import app.caloriecount.data.db.FoodFolder
import app.caloriecount.domain.DayOrder
import app.caloriecount.domain.InsertPoint
import app.caloriecount.domain.ItemRef
import app.caloriecount.domain.buildDayItems
import app.caloriecount.domain.movedOrder
import app.caloriecount.domain.order
import java.time.LocalDate

/** Reads and writes the order of a day's list: the main list and the foods inside each folder. */
class OrderRepository(private val db: AppDatabase) {
    private val foodDao = db.foodDao()
    private val folderDao = db.folderDao()

    private suspend fun items(date: LocalDate) = buildDayItems(foodDao.forDate(date), folderDao.forDate(date))

    suspend fun current(date: LocalDate): DayOrder = db.withTransaction { items(date).order() }

    /**
     * Renumbers each scope 0..n in the order given. Ids that are gone, on another date or in another scope are ignored,
     * and items [order] doesn't list keep their relative order after the listed ones.
     */
    suspend fun apply(date: LocalDate, order: DayOrder) {
        db.withTransaction {
            val entries = foodDao.forDate(date).associateBy { it.id }
            val folders = folderDao.forDate(date).associateBy { it.id }
            val now = buildDayItems(entries.values.toList(), folders.values.toList()).order()
            fun <T> merge(wanted: List<T>, existing: List<T>): List<T> {
                val valid = wanted.filter { it in existing }.distinct()
                return valid + existing.filter { it !in valid }
            }
            val changedFoods = mutableListOf<FoodEntry>()
            val changedFolders = mutableListOf<FoodFolder>()
            merge(order.top, now.top).forEachIndexed { i, ref ->
                when (ref) {
                    is ItemRef.Food -> entries.getValue(ref.id).takeIf { it.position != i }?.let { changedFoods += it.copy(position = i) }
                    is ItemRef.Folder -> folders.getValue(ref.id).takeIf { it.position != i }?.let { changedFolders += it.copy(position = i) }
                }
            }
            now.inFolders.forEach { (folderId, ids) ->
                merge(order.inFolders[folderId].orEmpty(), ids).forEachIndexed { i, id ->
                    entries.getValue(id).takeIf { it.position != i }?.let { changedFoods += it.copy(position = i) }
                }
            }
            if (changedFoods.isNotEmpty()) foodDao.updatePositions(changedFoods)
            if (changedFolders.isNotEmpty()) folderDao.updateAll(changedFolders)
        }
    }

    /**
     * Moves [ref] to [dest], deletes a folder this leaves empty and saves the positions, all together.
     * Null when nothing can be moved, or when no food changed folder.
     */
    suspend fun move(date: LocalDate, ref: ItemRef, dest: InsertPoint): FolderChange? = db.withTransaction {
        val items = items(date)
        val before = items.order()
        val moved = movedOrder(items, ref, dest) ?: return@withTransaction null
        var change: FolderChange? = null
        if (ref is ItemRef.Food) {
            val entry = foodDao.byId(ref.id)!!
            if (entry.folderId != dest.folderId) {
                val previous = entry.folderId?.let { folderDao.byId(it) }
                foodDao.update(entry.copy(folderId = dest.folderId))
                folderDao.deleteEmpty()
                change = FolderChange(
                    mapOf(entry.id to entry.folderId),
                    listOfNotNull(previous).filter { folderDao.byId(it.id) == null },
                    before,
                )
            }
        }
        apply(date, moved)
        change
    }
}
