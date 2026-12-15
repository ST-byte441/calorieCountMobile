package app.caloriecount.domain

import app.caloriecount.data.db.EntrySource
import app.caloriecount.data.db.FoodEntry
import app.caloriecount.data.db.FoodFolder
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
        assertEquals(DropAction.NewFolder(other, loose), dropAction(DragItem.Food(loose), DropTarget.OnFood(other, Zone.MIDDLE), items))
        assertEquals(DropAction.NewFolder(loose, inA), dropAction(DragItem.Food(inA), DropTarget.OnFood(loose, Zone.MIDDLE), items))
    }

    @Test fun ontoAFolderOrAFoodInsideMovesIn() {
        assertEquals(DropAction.MoveInto(10, loose), dropAction(DragItem.Food(loose), DropTarget.OnFolder(10, true, Zone.MIDDLE), items))
        assertEquals(DropAction.MoveInto(10, loose), dropAction(DragItem.Food(loose), DropTarget.OnFood(inA, Zone.MIDDLE), items))
        assertEquals(DropAction.MoveInto(11, inA), dropAction(DragItem.Food(inA), DropTarget.OnFolder(11, true, Zone.MIDDLE), items))
        assertEquals(DropAction.MoveInto(11, inA), dropAction(DragItem.Food(inA), DropTarget.OnFood(inB, Zone.MIDDLE), items))
    }

    @Test fun removeAreaTakesOut() {
        assertEquals(DropAction.TakeOut(inA), dropAction(DragItem.Food(inA), DropTarget.RemoveArea, items))
        assertEquals(DropAction.None, dropAction(DragItem.Food(loose), DropTarget.RemoveArea, items))
    }

    @Test fun nothingChangesOnItselfItsFolderOrElsewhere() {
        assertEquals(DropAction.None, dropAction(DragItem.Food(loose), DropTarget.OnFood(loose, Zone.MIDDLE), items))
        assertEquals(DropAction.None, dropAction(DragItem.Food(inA), DropTarget.OnFood(inA, Zone.MIDDLE), items))
        assertEquals(DropAction.None, dropAction(DragItem.Food(inA), DropTarget.OnFolder(10, true, Zone.MIDDLE), items))
        assertEquals(DropAction.None, dropAction(DragItem.Food(inA), DropTarget.OnFood(alsoInA, Zone.MIDDLE), items))
        assertEquals(DropAction.None, dropAction(DragItem.Food(loose), null, items))
    }

    // Main list: loose(1), folder 10 [inA 3, alsoInA 4], other(2), folder 11 [inB 5]
    private val items = listOf(
        DayItem.Food(loose),
        DayItem.Folder(FoodFolder(10, loose.date, "A", Instant.EPOCH), listOf(inA, alsoInA)),
        DayItem.Food(other),
        DayItem.Folder(FoodFolder(11, loose.date, "B", Instant.EPOCH), listOf(inB)),
    )
    private fun F(e: FoodEntry) = DragItem.Food(e)
    private val folderA = DragItem.Folder(10)
    private fun ins(food: FoodEntry, folder: Long?, i: Int) = DropAction.Insert(ItemRef.Food(food.id), InsertPoint(folder, i))
    private fun insF(id: Long, i: Int) = DropAction.Insert(ItemRef.Folder(id), InsertPoint(null, i))

    @Test fun foodRowEdgesInsertForAFood() {
        assertEquals(ins(other, null, 0), dropAction(F(other), DropTarget.OnFood(loose, Zone.TOP), items))
        assertEquals(ins(inB, 10, 1), dropAction(F(inB), DropTarget.OnFood(inA, Zone.BOTTOM), items))
        assertEquals(ins(inB, 10, 0), dropAction(F(inB), DropTarget.OnFood(inA, Zone.TOP), items))
        assertEquals(ins(loose, 10, 2), dropAction(F(loose), DropTarget.OnFood(alsoInA, Zone.BOTTOM), items))
        assertEquals(ins(inA, null, 1), dropAction(F(inA), DropTarget.OnFood(loose, Zone.BOTTOM), items))
    }

    @Test fun foodRowEdgesForAFolderGoAroundTheFolderWhenTheFoodIsInside() {
        assertEquals(insF(11, 1), dropAction(DragItem.Folder(11), DropTarget.OnFood(inA, Zone.TOP), items))
        assertEquals(insF(11, 2), dropAction(DragItem.Folder(11), DropTarget.OnFood(inA, Zone.BOTTOM), items))
        assertEquals(insF(10, 2), dropAction(folderA, DropTarget.OnFood(other, Zone.BOTTOM), items))
        assertEquals(insF(11, 0), dropAction(DragItem.Folder(11), DropTarget.OnFood(loose, Zone.TOP), items))
    }

    @Test fun foodRowMiddleForAFolderInsertsOnTheNearerSide() {
        assertEquals(insF(10, 2), dropAction(folderA, DropTarget.OnFood(other, Zone.MIDDLE), items))
        assertEquals(insF(10, 0), dropAction(folderA, DropTarget.OnFood(loose, Zone.MIDDLE), items))
        assertEquals(insF(11, 1), dropAction(DragItem.Folder(11), DropTarget.OnFood(inA, Zone.MIDDLE), items))
    }

    @Test fun folderHeaderTopInsertsBeforeIt() {
        assertEquals(ins(other, null, 1), dropAction(F(other), DropTarget.OnFolder(10, true, Zone.TOP), items))
        assertEquals(ins(inB, null, 1), dropAction(F(inB), DropTarget.OnFolder(10, false, Zone.TOP), items))
        assertEquals(insF(11, 1), dropAction(DragItem.Folder(11), DropTarget.OnFolder(10, true, Zone.TOP), items))
    }

    @Test fun folderHeaderMiddle() {
        assertEquals(DropAction.MoveInto(11, loose), dropAction(F(loose), DropTarget.OnFolder(11, true, Zone.MIDDLE), items))
        assertEquals(DropAction.None, dropAction(F(inA), DropTarget.OnFolder(10, true, Zone.MIDDLE), items))
        assertEquals(insF(10, 3), dropAction(folderA, DropTarget.OnFolder(11, true, Zone.MIDDLE), items))
        assertEquals(insF(11, 2), dropAction(DragItem.Folder(11), DropTarget.OnFood(other, Zone.MIDDLE), items))
    }

    @Test fun folderHeaderBottom() {
        assertEquals(ins(loose, 10, 0), dropAction(F(loose), DropTarget.OnFolder(10, true, Zone.BOTTOM), items))
        assertEquals(ins(loose, null, 1), dropAction(F(loose), DropTarget.OnFolder(10, false, Zone.BOTTOM), items))
        assertEquals(insF(10, 3), dropAction(folderA, DropTarget.OnFolder(11, true, Zone.BOTTOM), items))
        assertEquals(insF(10, 3), dropAction(folderA, DropTarget.OnFolder(11, false, Zone.BOTTOM), items))
    }

    @Test fun addRowPutsAFoodAtTheEndAndAFolderAfter() {
        for (zone in listOf(Zone.TOP, Zone.MIDDLE)) {
            assertEquals(ins(loose, 11, 1), dropAction(F(loose), DropTarget.OnAddRow(11, zone), items))
            assertEquals(ins(inA, 10, 1), dropAction(F(inA), DropTarget.OnAddRow(10, zone), items))
        }
        for (zone in Zone.entries) assertEquals(insF(10, 3), dropAction(folderA, DropTarget.OnAddRow(11, zone), items))
    }

    @Test fun addRowBottomPutsAFoodAfterTheFolder() {
        assertEquals(ins(loose, null, 1), dropAction(F(loose), DropTarget.OnAddRow(10, Zone.BOTTOM), items))
        assertEquals(ins(inA, null, 2), dropAction(F(inA), DropTarget.OnAddRow(10, Zone.BOTTOM), items))
    }

    @Test fun removeAreaDoesNothingForAFolder() {
        assertEquals(DropAction.None, dropAction(folderA, DropTarget.RemoveArea, items))
    }

    @Test fun insertThatChangesNothingIsNone() {
        assertEquals(DropAction.None, dropAction(folderA, DropTarget.OnFood(other, Zone.TOP), items))
        assertEquals(DropAction.None, dropAction(F(inA), DropTarget.OnFood(alsoInA, Zone.TOP), items))
        assertEquals(DropAction.None, dropAction(F(inA), DropTarget.OnFolder(10, true, Zone.BOTTOM), items))
        assertEquals(DropAction.None, dropAction(F(loose), DropTarget.OnFood(loose, Zone.TOP), items))
    }
}
