package app.caloriecount.data.db

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate

@Dao
interface FoodDao {
    @Query("SELECT * FROM food_entry WHERE date = :date ORDER BY createdAt, id")
    fun observeForDate(date: LocalDate): Flow<List<FoodEntry>>

    @Query(
        "SELECT date, SUM(calories) AS calories, COUNT(*) AS entryCount FROM food_entry " +
            "WHERE date BETWEEN :start AND :end GROUP BY date ORDER BY date",
    )
    fun observeTotalsBetween(start: LocalDate, end: LocalDate): Flow<List<DateTotal>>

    @Query("SELECT date FROM food_entry ORDER BY date LIMIT 1")
    fun observeFirstDate(): Flow<LocalDate?>

    @Query("SELECT * FROM food_entry WHERE date = :date ORDER BY createdAt, id")
    suspend fun forDate(date: LocalDate): List<FoodEntry>

    @Query("SELECT COUNT(*) FROM food_entry WHERE date = :date")
    suspend fun countForDate(date: LocalDate): Int

    @Query("SELECT * FROM food_entry WHERE id = :id")
    suspend fun byId(id: Long): FoodEntry?

    @Query("SELECT * FROM food_entry WHERE folderId = :folderId ORDER BY createdAt, id")
    suspend fun inFolder(folderId: Long): List<FoodEntry>

    @Insert suspend fun insertAll(entries: List<FoodEntry>): List<Long>
    @Update suspend fun update(entry: FoodEntry)
    @Update suspend fun updatePositions(entries: List<FoodEntry>)

    @Query("UPDATE food_entry SET tagId = NULL WHERE tagId = :tagId")
    suspend fun clearTag(tagId: Long)

    @Delete suspend fun delete(entry: FoodEntry)

    @Query("SELECT * FROM food_entry WHERE lower(trim(name)) = :normalized")
    suspend fun withNormalizedName(normalized: String): List<FoodEntry>

    @Query("SELECT * FROM food_entry ORDER BY id")
    suspend fun all(): List<FoodEntry>

    @Query("DELETE FROM food_entry")
    suspend fun deleteAll()
}
