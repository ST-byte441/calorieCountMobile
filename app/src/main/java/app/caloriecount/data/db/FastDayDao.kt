package app.caloriecount.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate

@Dao
interface FastDayDao {
    @Query("SELECT * FROM fast_day WHERE date BETWEEN :start AND :end ORDER BY date")
    fun observeBetween(start: LocalDate, end: LocalDate): Flow<List<FastDay>>

    @Query("SELECT date FROM fast_day ORDER BY date LIMIT 1")
    fun observeFirstDate(): Flow<LocalDate?>

    @Query("SELECT EXISTS(SELECT 1 FROM fast_day WHERE date = :date)")
    fun observeIsFast(date: LocalDate): Flow<Boolean>

    @Query("SELECT EXISTS(SELECT 1 FROM fast_day WHERE date = :date)")
    suspend fun isFast(date: LocalDate): Boolean

    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insert(day: FastDay)

    @Query("DELETE FROM fast_day WHERE date = :date")
    suspend fun delete(date: LocalDate)

    @Query("SELECT * FROM fast_day ORDER BY date")
    suspend fun all(): List<FastDay>

    @Query("DELETE FROM fast_day")
    suspend fun deleteAll()

    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertAll(days: List<FastDay>)
}
