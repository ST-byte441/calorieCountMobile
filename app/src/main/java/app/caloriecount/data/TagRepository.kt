package app.caloriecount.data

import androidx.room.withTransaction
import app.caloriecount.data.db.AppDatabase
import app.caloriecount.data.db.FoodTag
import app.caloriecount.data.db.FoodTagGroup
import app.caloriecount.domain.OTHER_GROUP
import app.caloriecount.domain.inShownOrder
import app.caloriecount.domain.isValidEmoji
import app.caloriecount.domain.missingDefaults
import kotlinx.coroutines.flow.Flow

enum class TagResult { OK, BLANK_NAME, DUPLICATE_NAME, BAD_EMOJI }

enum class GroupResult { OK, BLANK_NAME, DUPLICATE_NAME }

/**
 * The owner's tags and the groups they're in. Names are trimmed and unique ignoring case.
 * Every change ends with [renumber], so tag positions always follow the order shown.
 */
class TagRepository(private val db: AppDatabase) {
    private val dao = db.tagDao()
    private val foodDao = db.foodDao()

    fun observeAll(): Flow<List<FoodTag>> = dao.observeAll()

    fun observeGroups(): Flow<List<FoodTagGroup>> = dao.observeGroups()

    private fun check(emoji: String, name: String, others: List<FoodTag>): TagResult = when {
        name.isEmpty() -> TagResult.BLANK_NAME
        !isValidEmoji(emoji) -> TagResult.BAD_EMOJI
        others.any { it.name.equals(name, ignoreCase = true) } -> TagResult.DUPLICATE_NAME
        else -> TagResult.OK
    }

    private suspend fun renumber() {
        val before = dao.all().associateBy { it.id }
        inShownOrder(before.values.toList(), dao.allGroups()).forEach { if (it != before[it.id]) dao.update(it) }
    }

    /** Adds at the end of the group; a null or deleted [groupId] means Other. */
    suspend fun add(emoji: String, name: String, groupId: Long? = null): TagResult = db.withTransaction {
        val trimmed = name.trim()
        check(emoji.trim(), trimmed, dao.all()).also {
            if (it == TagResult.OK) {
                dao.insert(FoodTag(emoji = emoji.trim(), name = trimmed, position = Int.MAX_VALUE, groupId = groupId))
                renumber()
            }
        }
    }

    /** Foods keep their tag, since they point at its id. In a new group, the tag goes to the end. */
    suspend fun update(id: Long, emoji: String, name: String, groupId: Long?): TagResult = db.withTransaction {
        val tag = dao.byId(id) ?: return@withTransaction TagResult.OK
        val trimmed = name.trim()
        check(emoji.trim(), trimmed, dao.all().filter { it.id != id }).also {
            if (it == TagResult.OK) {
                val group = groupId?.let { g -> dao.groupById(g)?.id }
                val position = if (group == tag.groupId) tag.position else Int.MAX_VALUE
                dao.update(tag.copy(emoji = emoji.trim(), name = trimmed, position = position, groupId = group))
                renumber()
            }
        }
    }

    /** Untags the foods that have it, then deletes it. */
    suspend fun delete(id: Long) {
        db.withTransaction {
            dao.byId(id)?.let {
                foodDao.clearTag(id)
                dao.delete(it)
                renumber()
            }
        }
    }

    /** Moves the tag up (negative) or down by [delta] places in its group, stopping at the ends. */
    suspend fun moveBy(id: Long, delta: Int) {
        db.withTransaction {
            val tag = dao.byId(id) ?: return@withTransaction
            val list = dao.all().filter { it.groupId == tag.groupId }
            moved(list, list.indexOfFirst { it.id == id }, delta).forEachIndexed { i, t -> dao.update(t.copy(position = i)) }
            renumber()
        }
    }

    private fun <T> moved(list: List<T>, from: Int, delta: Int): List<T> =
        list.toMutableList().apply { add((from + delta).coerceIn(0, lastIndex), removeAt(from)) }

    /** Adds the default tags with these names that aren't there yet. A tag whose default group is gone goes to Other. */
    suspend fun addSuggested(names: Set<String>) {
        db.withTransaction {
            val groups = dao.allGroups()
            for (g in missingDefaults(dao.all())) {
                val groupId = groups.firstOrNull { it.name.equals(g.name, ignoreCase = true) }?.id
                for ((emoji, name) in g.tags) if (name in names) add(emoji, name, groupId)
            }
        }
    }

    private suspend fun checkGroup(name: String, exceptId: Long?): GroupResult = when {
        name.isEmpty() -> GroupResult.BLANK_NAME
        name.equals(OTHER_GROUP, ignoreCase = true) -> GroupResult.DUPLICATE_NAME
        dao.allGroups().any { it.id != exceptId && it.name.equals(name, ignoreCase = true) } -> GroupResult.DUPLICATE_NAME
        else -> GroupResult.OK
    }

    /** Adds an empty group after the others. */
    suspend fun addGroup(name: String): GroupResult = db.withTransaction {
        val trimmed = name.trim()
        checkGroup(trimmed, null).also {
            if (it == GroupResult.OK) dao.insertGroup(FoodTagGroup(name = trimmed, position = dao.allGroups().size))
        }
    }

    suspend fun renameGroup(id: Long, name: String): GroupResult = db.withTransaction {
        val group = dao.groupById(id) ?: return@withTransaction GroupResult.OK
        val trimmed = name.trim()
        checkGroup(trimmed, id).also { if (it == GroupResult.OK) dao.updateGroup(group.copy(name = trimmed)) }
    }

    /** Moves the group and its tags, stopping at the ends. Other always stays last. */
    suspend fun moveGroupBy(id: Long, delta: Int) {
        db.withTransaction {
            val list = dao.allGroups()
            val from = list.indexOfFirst { it.id == id }
            if (from < 0) return@withTransaction
            renumberGroups(moved(list, from, delta))
        }
    }

    /** Its tags move to the end of Other. */
    suspend fun deleteGroup(id: Long) {
        db.withTransaction {
            val group = dao.groupById(id) ?: return@withTransaction
            val all = dao.all()
            all.filter { it.groupId == id }.forEach { dao.update(it.copy(groupId = null, position = all.size + it.position)) }
            dao.deleteGroup(group)
            renumberGroups(dao.allGroups())
        }
    }

    private suspend fun renumberGroups(groups: List<FoodTagGroup>) {
        groups.forEachIndexed { i, g -> if (g.position != i) dao.updateGroup(g.copy(position = i)) }
        renumber()
    }
}
