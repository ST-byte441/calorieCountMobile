package app.caloriecount.domain

import app.caloriecount.data.db.FoodEntry
import app.caloriecount.data.db.FoodFolder
import app.caloriecount.data.db.FoodTag

sealed interface ItemRef {
    data class Food(val id: Long) : ItemRef
    data class Folder(val id: Long) : ItemRef
}

/** [top] is the main list; [inFolders] is each folder's food ids, in order. */
data class DayOrder(val top: List<ItemRef>, val inFolders: Map<Long, List<Long>>)

/** Where an item goes: inside [folderId] (null = main list) before the item now at [index] of that scope, the dragged item not counted. */
data class InsertPoint(val folderId: Long?, val index: Int)

enum class SortBy { TIME_ADDED, CATEGORY, CALORIES, NAME }

private fun DayItem.ref(): ItemRef = when (this) {
    is DayItem.Food -> ItemRef.Food(entry.id)
    is DayItem.Folder -> ItemRef.Folder(folder.id)
}

/** The order the list is shown in now. */
fun List<DayItem>.order(): DayOrder = DayOrder(
    map { it.ref() },
    filterIsInstance<DayItem.Folder>().associate { it.folder.id to it.entries.map { e -> e.id } },
)

private val addedOrder = compareBy<FoodEntry>({ it.createdAt }, { it.id })

private fun List<FoodEntry>.earliest(): FoodEntry = minWith(addedOrder)

/** The tag most of [entries] have, a tie going to the earlier tag; null when none has a known tag. */
fun majorityTag(entries: List<FoodEntry>, tags: List<FoodTag>): Long? {
    val rank = tags.sortedBy { it.position }.withIndex().associate { it.value.id to it.index }
    val counts = entries.mapNotNull { it.tagId }.filter { it in rank }.groupingBy { it }.eachCount()
    return counts.entries.maxWithOrNull(compareBy<Map.Entry<Long, Int>>({ it.value }, { -rank.getValue(it.key) }))?.key
}

/** The whole list and every folder sorted by [by]; ties go to the one added first. */
fun sortedOrder(items: List<DayItem>, by: SortBy, tags: List<FoodTag>): DayOrder {
    val rank = tags.sortedBy { it.position }.withIndex().associate { it.value.id to it.index }
    fun tagRank(id: Long?) = id?.let { rank[it] } ?: Int.MAX_VALUE
    fun foodKey(e: FoodEntry): Comparable<*> = when (by) {
        SortBy.TIME_ADDED -> 0
        SortBy.CATEGORY -> tagRank(e.tagId)
        SortBy.CALORIES -> -e.calories
        SortBy.NAME -> e.name.lowercase()
    }
    @Suppress("UNCHECKED_CAST")
    fun cmp(a: Comparable<*>, b: Comparable<*>) = (a as Comparable<Any>).compareTo(b)
    fun foodsSorted(entries: List<FoodEntry>) =
        entries.sortedWith(Comparator<FoodEntry> { a, b -> cmp(foodKey(a), foodKey(b)) }.then(addedOrder))
    class Row(val ref: ItemRef, val key: Comparable<*>, val first: FoodEntry)
    val rows = items.map { item ->
        when (item) {
            is DayItem.Food -> Row(item.ref(), foodKey(item.entry), item.entry)
            is DayItem.Folder -> Row(
                item.ref(),
                when (by) {
                    SortBy.TIME_ADDED -> 0
                    SortBy.CATEGORY -> tagRank(majorityTag(item.entries, tags))
                    SortBy.CALORIES -> -item.total
                    SortBy.NAME -> item.folder.name.lowercase()
                },
                item.entries.earliest(),
            )
        }
    }
    val top = rows.sortedWith(Comparator<Row> { a, b -> cmp(a.key, b.key) }.then(compareBy({ it.first.createdAt }, { it.first.id }))).map { it.ref }
    val inFolders = items.filterIsInstance<DayItem.Folder>().associate { it.folder.id to foodsSorted(it.entries).map { e -> e.id } }
    return DayOrder(top, inFolders)
}

/** Null when [ref] or the destination folder is gone, or a folder would go into a folder. */
fun movedOrder(items: List<DayItem>, ref: ItemRef, dest: InsertPoint): DayOrder? {
    val current = items.order()
    val exists = when (ref) {
        is ItemRef.Food -> current.top.contains(ref) || current.inFolders.values.any { ref.id in it }
        is ItemRef.Folder -> ItemRef.Folder(ref.id) in current.top
    }
    if (!exists) return null
    if (dest.folderId != null && (ref is ItemRef.Folder || dest.folderId !in current.inFolders)) return null
    val top = current.top.filter { it != ref }
    val inFolders = current.inFolders.mapValues { (_, ids) -> if (ref is ItemRef.Food) ids.filter { it != ref.id } else ids }
    return if (dest.folderId == null) {
        DayOrder(top.toMutableList().apply { add(dest.index.coerceIn(0, size), ref) }, inFolders)
    } else {
        ref as ItemRef.Food
        DayOrder(top, inFolders + (dest.folderId to inFolders.getValue(dest.folderId).toMutableList().apply { add(dest.index.coerceIn(0, size), ref.id) }))
    }
}

/**
 * Numbers each date's items by time added: a loose food by when it was added, a folder by its earliest food,
 * and the foods inside a folder by when they were added. Ties go to the lower id.
 */
fun timeAddedPositions(entries: List<FoodEntry>, folders: List<FoodFolder>): Pair<List<FoodEntry>, List<FoodFolder>> {
    class Unit(val date: java.time.LocalDate, val createdAt: java.time.Instant, val id: Long, val folderId: Long?)
    val inside = entries.filter { it.folderId != null }.groupBy { it.folderId }
    val units = entries.filter { it.folderId == null }.map { Unit(it.date, it.createdAt, it.id, null) } +
        folders.map { f ->
            val first = inside[f.id]?.earliest()
            Unit(f.date, first?.createdAt ?: f.createdAt, first?.id ?: f.id, f.id)
        }
    val foodPos = mutableMapOf<Long, Int>()
    val folderPos = mutableMapOf<Long, Int>()
    inside.values.forEach { group -> group.sortedWith(addedOrder).forEachIndexed { i, e -> foodPos[e.id] = i } }
    units.groupBy { it.date }.values.forEach { day ->
        day.sortedWith(compareBy({ it.createdAt }, { it.id })).forEachIndexed { i, u ->
            if (u.folderId == null) foodPos[u.id] = i else folderPos[u.folderId] = i
        }
    }
    return entries.map { it.copy(position = foodPos.getValue(it.id)) } to folders.map { it.copy(position = folderPos.getValue(it.id)) }
}
