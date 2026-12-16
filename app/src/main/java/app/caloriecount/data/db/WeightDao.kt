package app.caloriecount.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate

@Dao
interface WeightDao {
    @Query("SELECT * FROM weight_log WHERE date = :date ORDER BY minuteOfDay IS NOT NULL, minuteOfDay, id")
    fun observeDay(date: LocalDate): Flow<List<WeightLog>>

    @Query("SELECT * FROM weight_log WHERE date BETWEEN :start AND :end ORDER BY date, minuteOfDay IS NOT NULL, minuteOfDay, id")
    fun observeBetween(start: LocalDate, end: LocalDate): Flow<List<WeightLog>>

    @Query("SELECT * FROM weight_log ORDER BY date, minuteOfDay IS NOT NULL, minuteOfDay, id LIMIT 1")
    fun observeFirst(): Flow<WeightLog?>

    @Query("SELECT * FROM weight_log ORDER BY date DESC, minuteOfDay IS NOT NULL DESC, minuteOfDay DESC, id DESC LIMIT 1")
    fun observeLast(): Flow<WeightLog?>

    @Insert(onConflict = OnConflictStrategy.ABORT) suspend fun insert(log: WeightLog): Long

    @Query("UPDATE weight_log SET weightLb = :weightLb WHERE id = :id")
    suspend fun updateWeight(id: Long, weightLb: Double): Int

    @Query("DELETE FROM weight_log WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("SELECT * FROM weight_log ORDER BY date, minuteOfDay IS NOT NULL, minuteOfDay, id")
    suspend fun all(): List<WeightLog>

    @Query("DELETE FROM weight_log")
    suspend fun deleteAll()

    @Insert(onConflict = OnConflictStrategy.ABORT) suspend fun insertAll(logs: List<WeightLog>)
}
