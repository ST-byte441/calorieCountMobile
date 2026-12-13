package app.caloriecount.data

import app.caloriecount.data.db.AppDatabase
import app.caloriecount.data.db.WeightEntry
import app.caloriecount.domain.Period
import kotlinx.coroutines.flow.Flow
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate

class WeightRepository(db: AppDatabase) {
    private val dao = db.weightDao()

    fun observeAll(): Flow<List<WeightEntry>> = dao.observeAll()

    fun observeBetween(period: Period): Flow<List<WeightEntry>> = dao.observeBetween(period.start, period.end)

    suspend fun log(date: LocalDate, weightLb: Double) {
        require(weightLb in 50.0..1000.0) { "Weight must be in 50..1000 lb" }
        val rounded = BigDecimal(weightLb.toString()).setScale(1, RoundingMode.HALF_UP).toDouble()
        dao.upsert(WeightEntry(date, rounded))
    }

    suspend fun delete(date: LocalDate) = dao.delete(date)
}
