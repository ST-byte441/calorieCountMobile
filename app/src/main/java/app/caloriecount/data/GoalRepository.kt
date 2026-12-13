package app.caloriecount.data

import app.caloriecount.data.db.AppDatabase
import app.caloriecount.data.db.CalorieGoal
import app.caloriecount.domain.Today
import app.caloriecount.domain.goalFor
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class GoalRepository(db: AppDatabase, private val today: Today) {
    private val dao = db.goalDao()

    fun observeCurrentGoal(): Flow<Int> = dao.observeAll().map { goalFor(today.date(), it) }

    fun observeGoals(): Flow<List<CalorieGoal>> = dao.observeAll()

    suspend fun setGoal(calories: Int) {
        require(calories in 500..10000) { "Goal must be in 500..10000" }
        dao.upsert(CalorieGoal(today.date(), calories))
    }
}
