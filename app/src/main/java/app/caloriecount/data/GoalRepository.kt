package app.caloriecount.data

import androidx.room.withTransaction
import app.caloriecount.data.db.AppDatabase
import app.caloriecount.data.db.CalorieGoal
import app.caloriecount.domain.DEFAULT_GOAL_CALORIES
import app.caloriecount.domain.Today
import app.caloriecount.domain.goalFor
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.LocalDate

class GoalRepository(private val db: AppDatabase, private val today: Today) {
    private val dao = db.goalDao()

    fun observeCurrentGoal(): Flow<Int> = dao.observeAll().map { goalFor(today.date(), it) }

    fun observeGoals(): Flow<List<CalorieGoal>> = dao.observeAll()

    suspend fun setGoal(calories: Int) {
        require(calories in 500..10000) { "Goal must be in 500..10000" }
        db.withTransaction {
            // First ever goal: pin earlier days to the default so they don't adopt the new value.
            if (dao.all().isEmpty()) dao.upsert(CalorieGoal(LocalDate.of(1970, 1, 1), DEFAULT_GOAL_CALORIES))
            dao.upsert(CalorieGoal(today.date(), calories))
        }
    }
}
