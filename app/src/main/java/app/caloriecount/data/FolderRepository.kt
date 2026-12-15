package app.caloriecount.data

import androidx.room.withTransaction
import app.caloriecount.data.db.AppDatabase
import app.caloriecount.data.db.FoodEntry
import app.caloriecount.data.db.FoodFolder
import app.caloriecount.domain.DayOrder
import app.caloriecount.domain.ItemRef
import java.time.Instant
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * What Undo needs: the folder each food was in ([before], by entry id), the folders that disappeared,
 * and the day's order before the change ([beforeOrder]).
 */
data class FolderChange(val before: Map<Long, Long?>, val removed: List<FoodFolder>, val beforeOrder: DayOrder? = null)

/**
 * Groups the foods of a day. A folder and its foods have the same date, and a folder without foods is deleted.
 * Functions return null when there was nothing to change.
 */
class FolderRepository(private val db: AppDatabase, private val clock: () -> Instant = Instant::now) {
    private val foodDao = db.foodDao()
    private val folderDao = db.folderDao()

    private val orders = OrderRepository(db)

    private fun cleanName(name: String) = name.trim().ifEmpty { "Folder" }

    /** The new folder takes the place of the first food in [entryIds], and its foods are in the order given. */
    suspend fun create(name: String, entryIds: List<Long>): Pair<FoodFolder, FolderChange>? = db.withTransaction {
        val entries = entryIds.distinct().map { foodDao.byId(it) ?: return@withTransaction null }
        val date = entries.map { it.date }.distinct().singleOrNull() ?: return@withTransaction null
        val before = orders.current(date)
        val folder = FoodFolder(date = date, name = cleanName(name), createdAt = clock().truncatedTo(ChronoUnit.MILLIS))
        val id = folderDao.insert(folder)
        val change = assign(entries, id, date, before)
        val ids = entries.map { it.id }.toSet()
        val anchor = entries.first().let { first -> first.folderId?.let { ItemRef.Folder(it) } ?: ItemRef.Food(first.id) }
        val top = before.top.flatMap { ref ->
            when {
                ref is ItemRef.Food && ref.id in ids -> if (ref == anchor) listOf(ItemRef.Folder(id)) else emptyList()
                ref == anchor -> listOf(ref, ItemRef.Folder(id))
                else -> listOf(ref)
            }
        }
        orders.apply(date, DayOrder(top, before.inFolders.mapValues { (_, v) -> v.filter { it !in ids } } + (id to entries.map { it.id })))
        folder.copy(id = id) to change
    }

    /** A null [folderId] takes the food out of its folder. Into a folder it goes last; out of one, right after that folder. */
    suspend fun move(entryId: Long, folderId: Long?): FolderChange? = db.withTransaction {
        val entry = foodDao.byId(entryId)
        val allowed = folderId == null || folderDao.byId(folderId)?.date == entry?.date
        if (entry == null || entry.folderId == folderId || !allowed) return@withTransaction null
        val before = orders.current(entry.date)
        val change = assign(listOf(entry), folderId, entry.date, before)
        val ref = ItemRef.Food(entry.id)
        val without = before.inFolders.mapValues { (_, v) -> v.filter { it != entry.id } }
        val order = if (folderId != null) {
            DayOrder(before.top, without + (folderId to without[folderId].orEmpty() + entry.id))
        } else {
            val old = entry.folderId?.let { ItemRef.Folder(it) }
            DayOrder(if (old != null && old in before.top) before.top.flatMap { if (it == old) listOf(it, ref) else listOf(it) } else before.top + ref, without)
        }
        orders.apply(entry.date, order)
        change
    }

    suspend fun rename(folderId: Long, name: String) {
        db.withTransaction { folderDao.byId(folderId)?.let { folderDao.update(it.copy(name = cleanName(name))) } }
    }

    /** The foods take the folder's place, in folder order. */
    suspend fun ungroup(folderId: Long): FolderChange? = db.withTransaction {
        val entries = foodDao.inFolder(folderId)
        if (entries.isEmpty()) return@withTransaction null
        val date = entries.first().date
        val before = orders.current(date)
        val inOrder = before.inFolders[folderId].orEmpty().map { ItemRef.Food(it) }
        val change = assign(entries, null, date, before)
        orders.apply(date, DayOrder(before.top.flatMap { if (it == ItemRef.Folder(folderId)) inOrder else listOf(it) }, before.inFolders - folderId))
        change
    }

    /** Puts foods back where they were. Other changes made since are kept, and deleted foods stay deleted. */
    suspend fun undo(change: FolderChange) {
        db.withTransaction {
            change.removed.forEach { if (folderDao.byId(it.id) == null) folderDao.insert(it) }
            change.before.forEach { (entryId, folderId) ->
                val entry = foodDao.byId(entryId)
                if (entry != null && (folderId == null || folderDao.byId(folderId) != null)) {
                    foodDao.update(entry.copy(folderId = folderId))
                }
            }
            val date = change.before.keys.firstNotNullOfOrNull { foodDao.byId(it)?.date } ?: change.removed.firstOrNull()?.date
            if (date != null && change.beforeOrder != null) orders.apply(date, change.beforeOrder)
            folderDao.deleteEmpty()
        }
    }

    private suspend fun assign(entries: List<FoodEntry>, folderId: Long?, date: LocalDate, before: DayOrder): FolderChange {
        val previous = entries.mapNotNull { it.folderId }.distinct().mapNotNull { folderDao.byId(it) }
        entries.forEach { foodDao.update(it.copy(folderId = folderId)) }
        folderDao.deleteEmpty()
        return FolderChange(entries.associate { it.id to it.folderId }, previous.filter { folderDao.byId(it.id) == null }, before)
    }
}
