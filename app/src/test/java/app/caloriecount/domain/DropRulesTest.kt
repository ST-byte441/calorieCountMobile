package app.caloriecount.domain

import app.caloriecount.data.db.EntrySource
import app.caloriecount.data.db.FoodEntry
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

class DropRulesTest {
    private fun food(id: Long, folderId: Long? = null) =
        FoodEntry(id, LocalDate.of(2026, 12, 12), "Food $id", 100, EntrySource.MANUAL, Instant.EPOCH, folderId = folderId)

    private val loose = food(1)
    private val other = food(2)
    private val inA = food(3, folderId = 10)
    private val alsoInA = food(4, folderId = 10)
    private val inB = food(5, folderId = 11)

    @Test fun ontoALooseFoodMakesAFolder() {
        assertEquals(DropAction.NewFolder(other, loose), dropAction(loose, DropTarget.OnFood(other)))
        assertEquals(DropAction.NewFolder(loose, inA), dropAction(inA, DropTarget.OnFood(loose)))
    }

    @Test fun ontoAFolderOrAFoodInsideMovesIn() {
        assertEquals(DropAction.MoveInto(10, loose), dropAction(loose, DropTarget.OnFolder(10)))
        assertEquals(DropAction.MoveInto(10, loose), dropAction(loose, DropTarget.OnFood(inA)))
        assertEquals(DropAction.MoveInto(11, inA), dropAction(inA, DropTarget.OnFolder(11)))
        assertEquals(DropAction.MoveInto(11, inA), dropAction(inA, DropTarget.OnFood(inB)))
    }

    @Test fun removeAreaTakesOut() {
        assertEquals(DropAction.TakeOut(inA), dropAction(inA, DropTarget.RemoveArea))
        assertEquals(DropAction.None, dropAction(loose, DropTarget.RemoveArea))
    }

    @Test fun nothingChangesOnItselfItsFolderOrElsewhere() {
        assertEquals(DropAction.None, dropAction(loose, DropTarget.OnFood(loose)))
        assertEquals(DropAction.None, dropAction(inA, DropTarget.OnFood(inA)))
        assertEquals(DropAction.None, dropAction(inA, DropTarget.OnFolder(10)))
        assertEquals(DropAction.None, dropAction(inA, DropTarget.OnFood(alsoInA)))
        assertEquals(DropAction.None, dropAction(loose, null))
    }
}
