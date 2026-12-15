package app.caloriecount.data

import androidx.room.withTransaction
import app.caloriecount.data.db.AppDatabase
import app.caloriecount.data.db.FoodTag
import app.caloriecount.domain.isValidEmoji
import kotlinx.coroutines.flow.Flow

enum class TagResult { OK, BLANK_NAME, DUPLICATE_NAME, BAD_EMOJI }

/** The owner's list of tags. Names are trimmed and unique ignoring case. */
class TagRepository(private val db: AppDatabase) {
    private val dao = db.tagDao()
    private val foodDao = db.foodDao()

    fun observeAll(): Flow<List<FoodTag>> = dao.observeAll()

    private fun check(emoji: String, name: String, others: List<FoodTag>): TagResult = when {
        name.isEmpty() -> TagResult.BLANK_NAME
        !isValidEmoji(emoji) -> TagResult.BAD_EMOJI
        others.any { it.name.equals(name, ignoreCase = true) } -> TagResult.DUPLICATE_NAME
        else -> TagResult.OK
    }

    /** Adds at the end of the list. */
    suspend fun add(emoji: String, name: String): TagResult = db.withTransaction {
        val all = dao.all()
        val trimmed = name.trim()
        check(emoji.trim(), trimmed, all).also {
            if (it == TagResult.OK) dao.insert(FoodTag(emoji = emoji.trim(), name = trimmed, position = (all.maxOfOrNull { t -> t.position } ?: -1) + 1))
        }
    }

    /** Foods keep their tag, since they point at its id. */
    suspend fun update(id: Long, emoji: String, name: String): TagResult = db.withTransaction {
        val tag = dao.byId(id) ?: return@withTransaction TagResult.OK
        val trimmed = name.trim()
        check(emoji.trim(), trimmed, dao.all().filter { it.id != id }).also {
            if (it == TagResult.OK) dao.update(tag.copy(emoji = emoji.trim(), name = trimmed))
        }
    }

    /** Untags the foods that have it, then deletes it. */
    suspend fun delete(id: Long) {
        db.withTransaction {
            dao.byId(id)?.let {
                foodDao.clearTag(id)
                dao.delete(it)
            }
        }
    }

    /** Moves the tag up (negative) or down by [delta] places, stopping at the ends. */
    suspend fun moveBy(id: Long, delta: Int) {
        db.withTransaction {
            val list = dao.all().toMutableList()
            val from = list.indexOfFirst { it.id == id }
            if (from < 0) return@withTransaction
            val to = (from + delta).coerceIn(0, list.lastIndex)
            if (to == from) return@withTransaction
            list.add(to, list.removeAt(from))
            list.forEachIndexed { i, t -> if (t.position != i) dao.update(t.copy(position = i)) }
        }
    }
}
