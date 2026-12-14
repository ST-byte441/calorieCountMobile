package app.caloriecount.domain

import app.caloriecount.data.db.FoodEntry

/** What a dragged food is held over. */
sealed interface DropTarget {
    data class OnFood(val entry: FoodEntry) : DropTarget
    data class OnFolder(val folderId: Long) : DropTarget
    data object RemoveArea : DropTarget
}

sealed interface DropAction {
    data object None : DropAction
    data class NewFolder(val target: FoodEntry, val dragged: FoodEntry) : DropAction
    data class MoveInto(val folderId: Long, val dragged: FoodEntry) : DropAction
    data class TakeOut(val dragged: FoodEntry) : DropAction
}

/** What dropping [dragged] on [target] does. */
fun dropAction(dragged: FoodEntry, target: DropTarget?): DropAction = when (target) {
    null -> DropAction.None
    DropTarget.RemoveArea -> if (dragged.folderId != null) DropAction.TakeOut(dragged) else DropAction.None
    is DropTarget.OnFolder -> if (target.folderId != dragged.folderId) DropAction.MoveInto(target.folderId, dragged) else DropAction.None
    is DropTarget.OnFood -> {
        val folderId = target.entry.folderId
        when {
            target.entry.id == dragged.id -> DropAction.None
            folderId == null -> DropAction.NewFolder(target.entry, dragged)
            else -> dropAction(dragged, DropTarget.OnFolder(folderId))
        }
    }
}
