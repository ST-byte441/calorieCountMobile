package app.caloriecount.data

import app.caloriecount.data.db.AppDatabase
import app.caloriecount.data.db.WeightLog
import app.caloriecount.domain.Period
import app.caloriecount.domain.weighInOrder
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate

class WeightRepository(db: AppDatabase) {
    private val dao = db.weightDao()

    fun observeDay(date: LocalDate): Flow<List<WeightLog>> =
        dao.observeDay(date).map { it.sortedWith(weighInOrder) }

    fun observeBetween(period: Period): Flow<List<WeightLog>> = dao.observeBetween(period.start, period.end)

    suspend fun add(date: LocalDate, minuteOfDay: Int?, weightLb: Double): WeightLog {
        val log = WeightLog(date = date, minuteOfDay = minuteOfDay, weightLb = rounded(weightLb))
        return log.copy(id = dao.insert(log))
    }

    suspend fun updateWeight(id: Long, weightLb: Double) = dao.updateWeight(id, rounded(weightLb))

    suspend fun delete(id: Long) = dao.deleteById(id)

    /** Puts a deleted weigh-in back with its old id, date and time. */
    suspend fun restore(log: WeightLog) {
        dao.insert(log)
    }

    private fun rounded(weightLb: Double): Double {
        require(weightLb in 50.0..1000.0) { "Weight must be in 50..1000 lb" }
        return BigDecimal(weightLb.toString()).setScale(1, RoundingMode.HALF_UP).toDouble()
    }
}
