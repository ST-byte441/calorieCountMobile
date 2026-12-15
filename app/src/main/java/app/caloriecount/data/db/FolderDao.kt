package app.caloriecount.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate

@Dao
interface FolderDao {
    @Query("SELECT * FROM food_folder WHERE date = :date ORDER BY createdAt, id")
    fun observeForDate(date: LocalDate): Flow<List<FoodFolder>>

    @Query("SELECT * FROM food_folder WHERE date = :date ORDER BY createdAt, id")
    suspend fun forDate(date: LocalDate): List<FoodFolder>

    @Query("SELECT * FROM food_folder WHERE id = :id")
    suspend fun byId(id: Long): FoodFolder?

    @Insert suspend fun insert(folder: FoodFolder): Long
    @Update suspend fun update(folder: FoodFolder)
    @Update suspend fun updateAll(folders: List<FoodFolder>)

    /** Removes folders that no food points to. */
    @Query("DELETE FROM food_folder WHERE id NOT IN (SELECT folderId FROM food_entry WHERE folderId IS NOT NULL)")
    suspend fun deleteEmpty()

    @Query("SELECT * FROM food_folder ORDER BY id")
    suspend fun all(): List<FoodFolder>

    @Insert suspend fun insertAll(folders: List<FoodFolder>)

    @Query("DELETE FROM food_folder")
    suspend fun deleteAll()
}
