package app.caloriecount.domain

import app.caloriecount.data.db.FoodTag
import app.caloriecount.data.db.FoodTagGroup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TagListTest {
    private val a = FoodTagGroup(id = 1, name = "A", position = 0)
    private val b = FoodTagGroup(id = 2, name = "B", position = 1)
    private fun tag(id: Long, name: String, groupId: Long?) = FoodTag(id = id, emoji = "🍚", name = name, position = id.toInt(), groupId = groupId)

    // a1, a2, a3 are 1 to 3; b1 is 4; o1 and o2, in Other, are 5 and 6.
    private val tags = listOf(tag(1, "a1", 1), tag(2, "a2", 1), tag(3, "a3", 1), tag(4, "b1", 2), tag(5, "o1", null), tag(6, "o2", null))
    private val all = tagRows(tags, listOf(a, b), open = setOf(1, 2, null))

    private fun moveTag(id: Long, over: String, lower: Boolean, rows: List<TagRow> = all) = tagDrop(TagDrag.Tag(id), rows, over, lower)
    private fun moveGroup(id: Long, over: String, lower: Boolean, rows: List<TagRow> = all) = tagDrop(TagDrag.Group(id), rows, over, lower)
    private fun tagTo(id: Long, delta: Int, key: String, zone: Zone) = TagDrop(TagDrag.Tag(id), delta, key, zone)
    private fun groupTo(id: Long, delta: Int, key: String, zone: Zone) = TagDrop(TagDrag.Group(id), delta, key, zone)

    @Test fun closedGroupsShowOnlyHeadings() {
        assertEquals(listOf("group-1", "group-2", "group-null"), tagRows(tags, listOf(a, b), emptySet()).map { it.key })
        assertEquals(
            listOf("group-1", "group-2", "tag-4", "add-2", "group-null"), tagRows(tags, listOf(a, b), setOf(2L)).map { it.key },
        )
    }

    @Test fun noGroupsShowsEveryTag() {
        assertEquals(tags.map { "tag-${it.id}" }, tagRows(tags, emptyList(), emptySet()).map { it.key })
    }

    @Test fun tagMovesWithinItsGroup() {
        assertEquals(tagTo(1, 2, "tag-3", Zone.BOTTOM), moveTag(1, "tag-3", lower = true))
        assertEquals(tagTo(1, 1, "tag-3", Zone.TOP), moveTag(1, "tag-3", lower = false))
        assertEquals(tagTo(3, -1, "tag-2", Zone.TOP), moveTag(3, "tag-2", lower = false))
        assertEquals(tagTo(3, -2, "tag-1", Zone.TOP), moveTag(3, "group-1", lower = true))
        assertEquals(tagTo(1, 2, "tag-3", Zone.BOTTOM), moveTag(1, "add-1", lower = false))
    }

    @Test fun tagNeverLeavesItsGroup() {
        for (over in listOf("group-2", "tag-4", "add-2", "group-null", "tag-5")) {
            for (lower in listOf(true, false)) assertNull("$over $lower", moveTag(1, over, lower))
        }
        assertNull(moveTag(5, "add-1", lower = true))
    }

    @Test fun tagsInOtherReorder() {
        assertEquals(tagTo(5, 1, "tag-6", Zone.BOTTOM), moveTag(5, "tag-6", lower = true))
        assertEquals(tagTo(6, -1, "tag-5", Zone.TOP), moveTag(6, "group-null", lower = false))
    }

    @Test fun tagsReorderWithoutGroups() {
        val rows = tagRows(tags.map { it.copy(groupId = null) }, emptyList(), emptySet())
        assertEquals(tagTo(1, 5, "tag-6", Zone.BOTTOM), moveTag(1, "tag-6", lower = true, rows))
    }

    @Test fun groupGoesAboveOrBelowAWholeOpenGroup() {
        assertEquals(groupTo(2, -1, "group-1", Zone.TOP), moveGroup(2, "group-1", lower = true))
        assertEquals(groupTo(2, -1, "group-1", Zone.TOP), moveGroup(2, "tag-1", lower = true))
        assertEquals(groupTo(1, 1, "add-2", Zone.BOTTOM), moveGroup(1, "add-2", lower = false))
    }

    @Test fun closedGroupsSwapByHalf() {
        val c = FoodTagGroup(id = 3, name = "C", position = 2)
        val rows = tagRows(tags, listOf(a, b, c), emptySet())
        assertEquals(groupTo(1, 1, "group-3", Zone.TOP), moveGroup(1, "group-2", lower = true, rows))
        assertNull(moveGroup(1, "group-2", lower = false, rows))
        assertEquals(groupTo(1, 2, "group-3", Zone.BOTTOM), moveGroup(1, "group-3", lower = true, rows))
        assertEquals(groupTo(3, -2, "group-1", Zone.TOP), moveGroup(3, "group-1", lower = false, rows))
    }

    @Test fun groupStaysAboveOther() {
        for (over in listOf("group-null", "tag-5", "tag-6")) assertEquals(groupTo(1, 1, "add-2", Zone.BOTTOM), moveGroup(1, over, lower = true))
    }

    @Test fun samePlaceIsNull() {
        assertNull(moveTag(1, "tag-1", lower = true))
        assertNull(moveTag(1, "tag-2", lower = false))
        assertNull(moveTag(1, "group-1", lower = true))
        assertNull(moveGroup(2, "tag-5", lower = true))
        assertNull(moveGroup(1, "tag-2", lower = true))
    }

    @Test fun unknownRowIsNull() {
        assertNull(moveTag(1, "gone", lower = true))
        assertNull(moveTag(99, "tag-1", lower = true))
        assertNull(moveGroup(99, "group-1", lower = true))
    }
}
