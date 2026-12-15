package app.caloriecount.domain

import app.caloriecount.data.db.FoodEntry

/** Which part of a row a drag is over: the top or bottom edge inserts, the middle groups. */
enum class Zone { TOP, MIDDLE, BOTTOM }

/** What is being dragged. */
sealed interface DragItem {
    data class Food(val entry: FoodEntry) : DragItem
    data class Folder(val folderId: Long) : DragItem
}

/** What a dragged item is held over. */
sealed interface DropTarget {
    data class OnFood(val entry: FoodEntry, val zone: Zone) : DropTarget
    data class OnFolder(val folderId: Long, val open: Boolean, val zone: Zone) : DropTarget
    data class OnAddRow(val folderId: Long, val zone: Zone) : DropTarget
    data object RemoveArea : DropTarget
}

sealed interface DropAction {
    data object None : DropAction
    data class NewFolder(val target: FoodEntry, val dragged: FoodEntry) : DropAction
    data class MoveInto(val folderId: Long, val dragged: FoodEntry) : DropAction
    data class TakeOut(val dragged: FoodEntry) : DropAction
    data class Insert(val ref: ItemRef, val dest: InsertPoint) : DropAction
}

/** What dropping [dragged] on [target] does. */
fun dropAction(dragged: DragItem, target: DropTarget?, items: List<DayItem>): DropAction {
    val ref = when (dragged) {
        is DragItem.Food -> ItemRef.Food(dragged.entry.id)
        is DragItem.Folder -> ItemRef.Folder(dragged.folderId)
    }
    val draggedFood = (dragged as? DragItem.Food)?.entry
    val current = items.order()

    fun scope(folderId: Long?): List<ItemRef> =
        if (folderId == null) current.top else current.inFolders[folderId].orEmpty().map { ItemRef.Food(it) }
    /** Index of [anchor] in the scope with the dragged item left out, plus [offset]. */
    fun at(folderId: Long?, anchor: ItemRef, offset: Int): DropAction {
        val rest = scope(folderId).filter { it != ref }
        val i = rest.indexOf(anchor)
        return if (i < 0) DropAction.None else insert(items, ref, InsertPoint(folderId, i + offset))
    }
    fun end(folderId: Long) = insert(items, ref, InsertPoint(folderId, scope(folderId).count { it != ref }))
    fun start(folderId: Long) = insert(items, ref, InsertPoint(folderId, 0))
    /** A folder has no half to aim at, so a middle drop goes past the row it is dragged towards. */
    fun nearer(anchor: ItemRef): DropAction {
        val from = current.top.indexOf(ref)
        return at(null, anchor, if (from in 0 until current.top.indexOf(anchor)) 1 else 0)
    }
    fun zoned(zone: Zone, folderId: Long?, anchor: ItemRef) = when (zone) {
        Zone.TOP -> at(folderId, anchor, 0)
        else -> at(folderId, anchor, 1)
    }

    return when (target) {
        null -> DropAction.None
        DropTarget.RemoveArea -> if (draggedFood?.folderId != null) DropAction.TakeOut(draggedFood) else DropAction.None
        is DropTarget.OnFood -> {
            val entry = target.entry
            val anchor = ItemRef.Food(entry.id)
            val inFolder = entry.folderId
            when {
                dragged is DragItem.Folder -> {
                    val topAnchor = if (inFolder != null) ItemRef.Folder(inFolder) else anchor
                    if (target.zone == Zone.MIDDLE) nearer(topAnchor) else zoned(target.zone, null, topAnchor)
                }
                target.zone != Zone.MIDDLE -> zoned(target.zone, inFolder, anchor)
                entry.id == draggedFood!!.id -> DropAction.None
                inFolder == null -> DropAction.NewFolder(entry, draggedFood)
                inFolder == draggedFood.folderId -> DropAction.None
                else -> DropAction.MoveInto(inFolder, draggedFood)
            }
        }
        is DropTarget.OnFolder -> {
            val anchor = ItemRef.Folder(target.folderId)
            when (target.zone) {
                Zone.TOP -> at(null, anchor, 0)
                Zone.MIDDLE -> when {
                    dragged is DragItem.Folder -> nearer(anchor)
                    target.folderId == draggedFood!!.folderId -> DropAction.None
                    else -> DropAction.MoveInto(target.folderId, draggedFood)
                }
                Zone.BOTTOM -> if (draggedFood != null && target.open) start(target.folderId) else at(null, anchor, 1)
            }
        }
        is DropTarget.OnAddRow ->
            if (draggedFood != null && target.zone != Zone.BOTTOM) end(target.folderId)
            else at(null, ItemRef.Folder(target.folderId), 1)
    }
}

private fun insert(items: List<DayItem>, ref: ItemRef, dest: InsertPoint): DropAction {
    val moved = movedOrder(items, ref, dest) ?: return DropAction.None
    return if (moved == items.order()) DropAction.None else DropAction.Insert(ref, dest)
}
