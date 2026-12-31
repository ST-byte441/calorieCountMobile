package app.caloriecount.domain

import app.caloriecount.data.db.FoodTag
import app.caloriecount.data.db.FoodTagGroup

/** One line of the Tags screen. [key] stays the same while it moves. */
sealed interface TagRow {
    val key: String

    data class Heading(val section: TagSection, val open: Boolean) : TagRow {
        override val key = "group-${section.group?.id}"
    }
    data class Tag(val tag: FoodTag) : TagRow {
        override val key = "tag-${tag.id}"
    }
    data class Add(val group: FoodTagGroup) : TagRow {
        override val key = "add-${group.id}"
    }
}

/** The screen's lines; only the groups in [open] (null for Other) show their tags. Without any groups, just the tags. */
fun tagRows(tags: List<FoodTag>, groups: List<FoodTagGroup>, open: Set<Long?>): List<TagRow> = buildList {
    for (s in tagSections(tags, groups)) {
        // With no groups at all, "Other" would head the whole list.
        if (groups.isNotEmpty()) {
            val isOpen = s.group?.id in open
            add(TagRow.Heading(s, isOpen))
            if (!isOpen) continue
        }
        s.tags.forEach { add(TagRow.Tag(it)) }
        if (s.group != null) add(TagRow.Add(s.group))
    }
}

/** What is being dragged on the Tags screen. */
sealed interface TagDrag {
    data class Tag(val id: Long) : TagDrag
    data class Group(val id: Long) : TagDrag
}

/** Letting go moves [item] by [delta] places. The line showing it goes on the [lineZone] edge of the row [lineKey]. */
data class TagDrop(val item: TagDrag, val delta: Int, val lineKey: String, val lineZone: Zone)

/**
 * What letting go of [item] over the row [overKey] would do; null when nothing would change. A tag only moves within its
 * group. A group goes above or below a whole group, never inside it, and always stays above Other.
 */
fun tagDrop(item: TagDrag, rows: List<TagRow>, overKey: String, lowerHalf: Boolean): TagDrop? {
    val blocks = blocks(rows)
    val over = blocks.indexOfFirst { block -> block.any { it.key == overKey } }
    if (over < 0) return null
    val half = if (lowerHalf) 1 else 0
    val row = blocks[over].indexOfFirst { it.key == overKey }
    return when (item) {
        is TagDrag.Tag -> {
            val tags = blocks[over].filterIsInstance<TagRow.Tag>()
            val from = tags.indexOfFirst { it.tag.id == item.id }
            val gap = when (val r = blocks[over][row]) {
                is TagRow.Heading -> 0
                is TagRow.Tag -> tags.indexOf(r) + half
                is TagRow.Add -> tags.size
            }
            drop(item, tags.map { listOf(it) }, from, gap)
        }
        is TagDrag.Group -> {
            val groups = blocks.filter { (it.first() as? TagRow.Heading)?.section?.group != null }
            val from = groups.indexOfFirst { (it.first() as TagRow.Heading).section.group?.id == item.id }
            // Other comes after every group, so over it the gap is the last one.
            val gap = if (over >= groups.size) groups.size else over + if (row * 2 + half < blocks[over].size) 0 else 1
            drop(item, groups, from, gap)
        }
    }
}

/** Each heading with the rows under it; without headings, all rows together. */
private fun blocks(rows: List<TagRow>): List<List<TagRow>> = buildList<MutableList<TagRow>> {
    for (r in rows) if (r is TagRow.Heading || isEmpty()) add(mutableListOf(r)) else last().add(r)
}

/** Moves the block at [from] to the [gap] before the block with that index. */
private fun drop(item: TagDrag, blocks: List<List<TagRow>>, from: Int, gap: Int): TagDrop? {
    // The gaps on both sides of the item are where it already is.
    if (from < 0 || gap == from || gap == from + 1) return null
    val delta = if (gap > from) gap - 1 - from else gap - from
    val below = blocks.getOrNull(gap)
    return if (below != null) TagDrop(item, delta, below.first().key, Zone.TOP) else TagDrop(item, delta, blocks.last().last().key, Zone.BOTTOM)
}
