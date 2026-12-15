package app.caloriecount.data

import androidx.room.withTransaction
import app.caloriecount.data.db.AppDatabase
import app.caloriecount.data.db.EntrySource
import app.caloriecount.data.db.FastDay
import app.caloriecount.data.db.FoodEntry
import app.caloriecount.data.db.FoodFolder
import app.caloriecount.data.db.serving
import app.caloriecount.data.db.withServing
import app.caloriecount.domain.CalendarDay
import app.caloriecount.domain.DayItem
import app.caloriecount.domain.DaySummary
import app.caloriecount.domain.DayState
import app.caloriecount.domain.Period
import app.caloriecount.domain.Serving
import app.caloriecount.domain.Today
import app.caloriecount.domain.buildDayItems
import app.caloriecount.domain.buildDaySummaries
import app.caloriecount.domain.calendarDays
import app.caloriecount.domain.dayState
import app.caloriecount.domain.goalFor
import app.caloriecount.domain.normalizeName
import app.caloriecount.domain.roundAmount
import app.caloriecount.domain.toFtsQuery
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit

data class NewEntry(val name: String, val serving: Serving, val tagId: Long? = null) {
    constructor(name: String, calories: Int, tagId: Long? = null) : this(name, Serving(calories), tagId)
}

/** The row after adding a suggestion, and how it was [before]; null when the add made a new row. */
data class SuggestionAdd(val entry: FoodEntry, val before: FoodEntry?)

/** The row as it was stored, which can be newer than the one on screen, and the [folder] it was in. */
data class DeletedEntry(val entry: FoodEntry, val folder: FoodFolder?)

/** A re-estimated [folder]: the foods it had, and the ones that replaced them. */
data class ReplacedFolder(val folder: FoodFolder, val removed: List<FoodEntry>, val added: List<FoodEntry>)

data class DayView(
    val date: LocalDate,
    val state: DayState,
    val entries: List<FoodEntry>,
    val total: Int,
    val goal: Int,
    val items: List<DayItem>,
) {
    val isOver: Boolean get() = state == DayState.LOGGED && total > goal
}

class DayRepository(
    private val db: AppDatabase,
    private val today: Today,
    private val clock: () -> Instant = Instant::now,
) {
    private val foodDao = db.foodDao()
    private val fastDao = db.fastDayDao()
    private val goalDao = db.goalDao()
    private val folderDao = db.folderDao()
    private val tagDao = db.tagDao()
    private val suggestionDao = db.suggestionDao()

    fun observeDay(date: LocalDate): Flow<DayView> =
        combine(
            foodDao.observeForDate(date), fastDao.observeIsFast(date), goalDao.observeAll(), folderDao.observeForDate(date),
        ) { entries, fast, goals, folders ->
            DayView(
                date = date,
                state = dayState(date, entries.size, fast, today.date()),
                entries = entries,
                total = entries.sumOf { it.calories },
                goal = goalFor(date, goals),
                items = buildDayItems(entries, folders),
            )
        }

    fun observeSummaries(period: Period): Flow<List<DaySummary>> =
        combine(
            foodDao.observeTotalsBetween(period.start, period.end),
            fastDao.observeBetween(period.start, period.end),
            goalDao.observeAll(),
        ) { totals, fasts, goals ->
            buildDaySummaries(period, totals, fasts.map { it.date }.toSet(), goals, today.date())
        }

    fun observeCalendar(month: YearMonth): Flow<List<CalendarDay>> {
        val firstUsed = combine(foodDao.observeFirstDate(), fastDao.observeFirstDate()) { food, fast ->
            listOfNotNull(food, fast).minOrNull()
        }
        return combine(observeSummaries(Period(month.atDay(1), month.atEndOfMonth())), firstUsed, ::calendarDays)
    }

    suspend fun isFast(date: LocalDate): Boolean = fastDao.isFast(date)

    /** The folder to add to, or null when it's gone or on another day. */
    private suspend fun usableFolder(folderId: Long?, date: LocalDate): Long? =
        folderId?.let { folderDao.byId(it) }?.takeIf { it.date == date }?.id

    /** Returns the inserted rows with their generated ids. Without a usable folder they are on their own. */
    suspend fun addEntries(
        date: LocalDate, items: List<NewEntry>, source: EntrySource, folderId: Long? = null,
    ): List<FoodEntry> {
        val cleaned = items.map { it.copy(name = it.name.trim()) }
        require(cleaned.all { it.name.isNotEmpty() }) { "Entry name must not be blank" }
        require(cleaned.all { it.serving.total != null }) { "Calories must be in 0..20000" }
        if (cleaned.isEmpty()) return emptyList()
        return db.withTransaction {
            fastDao.delete(date)
            val now = clock().truncatedTo(ChronoUnit.MILLIS) // DB stores epoch millis
            val folder = usableFolder(folderId, date)
            val start = if (folder == null) {
                maxOf(
                    foodDao.forDate(date).filter { it.folderId == null }.maxOfOrNull { it.position } ?: -1,
                    folderDao.forDate(date).maxOfOrNull { it.position } ?: -1,
                ) + 1
            } else {
                (foodDao.inFolder(folder).maxOfOrNull { it.position } ?: -1) + 1
            }
            val liveTags = tagDao.all().map { it.id }.toSet()
            val rows = cleaned.mapIndexed { i, it ->
                FoodEntry(
                    date = date, name = it.name, calories = 0, source = source, createdAt = now, folderId = folder, position = start + i,
                    tagId = it.tagId?.takeIf { id -> id in liveTags },
                )
                    .withServing(it.serving)
            }
            val ids = foodDao.insertAll(rows)
            rows.zip(ids) { row, id -> row.copy(id = id) }
        }
    }

    /** Adds to the latest entry that day with the same name and label in the same place, or makes a new one. */
    suspend fun addSuggestion(
        date: LocalDate, name: String, serving: Serving, folderId: Long? = null, tagId: Long? = null,
    ): SuggestionAdd = db.withTransaction {
        val folder = usableFolder(folderId, date)
        val match = foodDao.forDate(date).lastOrNull {
            it.folderId == folder && normalizeName(it.name) == normalizeName(name) && it.labelCalories == serving.calories && it.labelPer == serving.per
        }
        val combined = match?.serving?.let { it.copy(amount = roundAmount(it.amount + serving.amount)) }
        if (match != null && combined?.total != null) {
            val merged = match.withServing(combined).copy(portion = serving.amount)
            foodDao.update(merged)
            SuggestionAdd(merged, match)
        } else {
            SuggestionAdd(addEntries(date, listOf(NewEntry(name, serving, tagId)), EntrySource.MANUAL, folder).single(), null)
        }
    }

    /** Takes [add] back. Later taps on + and − are kept, and an entry since edited or deleted is left alone. */
    suspend fun undo(add: SuggestionAdd) {
        db.withTransaction {
            val before = add.before
            if (before == null) {
                foodDao.delete(add.entry)
                folderDao.deleteEmpty()
                return@withTransaction
            }
            val now = foodDao.byId(add.entry.id)
            if (now == add.entry) {
                foodDao.update(before)
            } else if (now != null && now.name == before.name && now.serving.copy(amount = before.amount) == before.serving) {
                val without = now.serving.copy(amount = roundAmount(now.amount - (add.entry.amount - before.amount)))
                if (without.total != null) foodDao.update(now.withServing(without).copy(portion = before.portion))
            }
        }
    }

    suspend fun markFast(date: LocalDate): Boolean = db.withTransaction {
        if (foodDao.countForDate(date) > 0) {
            false
        } else {
            fastDao.insert(FastDay(date))
            true
        }
    }

    suspend fun unmarkFast(date: LocalDate) = fastDao.delete(date)

    /** Changes only what the edit dialog shows, so a folder change made meanwhile is kept. */
    suspend fun editEntry(id: Long, name: String, serving: Serving, tagId: Long?) {
        db.withTransaction {
            val tag = tagId?.takeIf { tagDao.byId(it) != null }
            foodDao.byId(id)?.let { foodDao.update(it.copy(name = name, tagId = tag).withServing(serving)) }
        }
    }

    /** The tag of the newest food with this name, or null if it had none or the tag is gone. */
    suspend fun rememberedTag(name: String): Long? {
        val wanted = normalizeName(name)
        if (wanted.isEmpty()) return null
        val fts = toFtsQuery(name)
        val candidates = if (fts == null) foodDao.withNormalizedName(wanted) else suggestionDao.matchingEntries(fts)
        val newest = candidates.filter { normalizeName(it.name) == wanted }
            .maxWithOrNull(compareBy<FoodEntry>({ it.date }, { it.createdAt }, { it.id }))
        return newest?.tagId?.takeIf { tagDao.byId(it) != null }
    }

    /** Adds [delta] units. Does nothing if the entry is gone or the result isn't allowed. */
    suspend fun changeAmount(id: Long, delta: Int) {
        db.withTransaction {
            val entry = foodDao.byId(id)
            val serving = entry?.serving?.step(delta)
            if (entry != null && serving != null) foodDao.update(entry.withServing(serving))
        }
    }

    /** Also deletes a folder this leaves empty. Null if the entry was already gone. */
    suspend fun deleteEntry(entry: FoodEntry): DeletedEntry? = db.withTransaction {
        foodDao.byId(entry.id)?.let { stored ->
            val folder = stored.folderId?.let { folderDao.byId(it) }
            foodDao.delete(stored)
            folderDao.deleteEmpty()
            DeletedEntry(stored, folder)
        }
    }

    /** Brings [folder] back too if it's gone. Without it, the entry comes back outside any folder. */
    suspend fun restoreEntry(entry: FoodEntry, folder: FoodFolder? = null) {
        db.withTransaction {
            fastDao.delete(entry.date)
            val folderId = entry.folderId?.let { folderDao.byId(it)?.id ?: folder?.let { f -> folderDao.insert(f) } }
            val tag = entry.tagId?.takeIf { tagDao.byId(it) != null }
            foodDao.insertAll(listOf(entry.copy(folderId = folderId, tagId = tag)))
        }
    }

    /** The folder and its foods in their order, or null if it's gone. */
    suspend fun folderWithFoods(folderId: Long): Pair<FoodFolder, List<FoodEntry>>? = db.withTransaction {
        folderDao.byId(folderId)?.let { it to foodDao.inFolder(it.id).sortedWith(compareBy({ e -> e.position }, { e -> e.createdAt }, { e -> e.id })) }
    }

    /**
     * Replaces the foods in the folder now, whatever they are, with [items] in that order. The folder keeps its id, name
     * and place, and the new foods keep the earliest time of the old ones. Null, changing nothing, if the folder is gone
     * or [items] is empty.
     */
    suspend fun replaceFolderFoods(folderId: Long, items: List<NewEntry>): ReplacedFolder? {
        val cleaned = items.map { it.copy(name = it.name.trim()) }
        require(cleaned.all { it.name.isNotEmpty() }) { "Entry name must not be blank" }
        require(cleaned.all { it.serving.total != null }) { "Calories must be in 0..20000" }
        if (cleaned.isEmpty()) return null
        return db.withTransaction {
            val folder = folderDao.byId(folderId) ?: return@withTransaction null
            val removed = foodDao.inFolder(folder.id)
            val createdAt = removed.minOfOrNull { it.createdAt } ?: clock().truncatedTo(ChronoUnit.MILLIS)
            removed.forEach { foodDao.delete(it) }
            val liveTags = tagDao.all().map { it.id }.toSet()
            val rows = cleaned.mapIndexed { i, it ->
                FoodEntry(
                    date = folder.date, name = it.name, calories = 0, source = EntrySource.LLM, createdAt = createdAt,
                    folderId = folder.id, position = i, tagId = it.tagId?.takeIf { id -> id in liveTags },
                ).withServing(it.serving)
            }
            val ids = foodDao.insertAll(rows)
            ReplacedFolder(folder, removed, rows.zip(ids) { row, id -> row.copy(id = id) })
        }
    }

    /** Takes back [r]: the new foods still there go, and the old ones come back as they were, with their folder. */
    suspend fun undoReplace(r: ReplacedFolder) {
        db.withTransaction {
            r.added.forEach { added -> foodDao.byId(added.id)?.let { foodDao.delete(it) } }
            if (folderDao.byId(r.folder.id) == null) folderDao.insert(r.folder)
            val liveTags = tagDao.all().map { it.id }.toSet()
            val back = r.removed.filter { foodDao.byId(it.id) == null }.map { it.copy(tagId = it.tagId?.takeIf { id -> id in liveTags }) }
            if (back.isNotEmpty()) {
                fastDao.delete(r.folder.date)
                foodDao.insertAll(back)
            }
            folderDao.deleteEmpty()
        }
    }
}
