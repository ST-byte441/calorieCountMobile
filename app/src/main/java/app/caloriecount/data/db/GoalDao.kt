package app.caloriecount.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface GoalDao {
    @Query("SELECT * FROM calorie_goal ORDER BY effectiveFrom")
    fun observeAll(): Flow<List<CalorieGoal>>

    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun upsert(goal: CalorieGoal)

    @Query("SELECT * FROM calorie_goal ORDER BY effectiveFrom")
    suspend fun all(): List<CalorieGoal>

    @Query("DELETE FROM calorie_goal")
    suspend fun deleteAll()

    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertAll(goals: List<CalorieGoal>)
}
