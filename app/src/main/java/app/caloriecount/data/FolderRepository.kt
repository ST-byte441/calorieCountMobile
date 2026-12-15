package app.caloriecount.data

import androidx.room.withTransaction
import app.caloriecount.data.db.AppDatabase
import app.caloriecount.data.db.FoodEntry
import app.caloriecount.data.db.FoodFolder
import java.time.Instant
import java.time.temporal.ChronoUnit

/** What Undo needs: the folder each food was in ([before], by entry id) and the folders that disappeared. */
data class FolderChange(val before: Map<Long, Long?>, val removed: List<FoodFolder>)

/**
 * Groups the foods of a day. A folder and its foods have the same date, and a folder without foods is deleted.
 * Functions return null when there was nothing to change.
 */
class FolderRepository(private val db: AppDatabase, private val clock: () -> Instant = Instant::now) {
    private val foodDao = db.foodDao()
    private val folderDao = db.folderDao()

    private fun cleanName(name: String) = name.trim().ifEmpty { "Folder" }

    suspend fun create(name: String, entryIds: List<Long>): Pair<FoodFolder, FolderChange>? = db.withTransaction {
        val entries = entryIds.distinct().map { foodDao.byId(it) ?: return@withTransaction null }
        val date = entries.map { it.date }.distinct().singleOrNull() ?: return@withTransaction null
        val folder = FoodFolder(date = date, name = cleanName(name), createdAt = clock().truncatedTo(ChronoUnit.MILLIS))
        val id = folderDao.insert(folder)
        folder.copy(id = id) to assign(entries, id)
    }

    /** A null [folderId] takes the food out of its folder. */
    suspend fun move(entryId: Long, folderId: Long?): FolderChange? = db.withTransaction {
        val entry = foodDao.byId(entryId)
        val allowed = folderId == null || folderDao.byId(folderId)?.date == entry?.date
        if (entry == null || entry.folderId == folderId || !allowed) null else assign(listOf(entry), folderId)
    }

    suspend fun rename(folderId: Long, name: String) {
        db.withTransaction { folderDao.byId(folderId)?.let { folderDao.update(it.copy(name = cleanName(name))) } }
    }

    suspend fun ungroup(folderId: Long): FolderChange? = db.withTransaction {
        foodDao.inFolder(folderId).takeIf { it.isNotEmpty() }?.let { assign(it, null) }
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
            folderDao.deleteEmpty()
        }
    }

    private suspend fun assign(entries: List<FoodEntry>, folderId: Long?): FolderChange {
        val previous = entries.mapNotNull { it.folderId }.distinct().mapNotNull { folderDao.byId(it) }
        entries.forEach { foodDao.update(it.copy(folderId = folderId)) }
        folderDao.deleteEmpty()
        return FolderChange(entries.associate { it.id to it.folderId }, previous.filter { folderDao.byId(it.id) == null })
    }
}
