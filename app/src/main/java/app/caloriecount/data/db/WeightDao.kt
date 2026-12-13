package app.caloriecount.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate

@Dao
interface WeightDao {
    @Query("SELECT * FROM weight_entry ORDER BY date DESC")
    fun observeAll(): Flow<List<WeightEntry>>

    @Query("SELECT * FROM weight_entry WHERE date BETWEEN :start AND :end ORDER BY date ASC")
    fun observeBetween(start: LocalDate, end: LocalDate): Flow<List<WeightEntry>>

    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun upsert(entry: WeightEntry)

    @Query("DELETE FROM weight_entry WHERE date = :date")
    suspend fun delete(date: LocalDate)

    @Query("SELECT * FROM weight_entry ORDER BY date")
    suspend fun all(): List<WeightEntry>

    @Query("DELETE FROM weight_entry")
    suspend fun deleteAll()

    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertAll(entries: List<WeightEntry>)
}
