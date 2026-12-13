package app.caloriecount.data.db

import androidx.room.Entity
import androidx.room.Fts4
import androidx.room.FtsOptions
import androidx.room.Index
import androidx.room.PrimaryKey
import java.time.Instant
import java.time.LocalDate

enum class EntrySource { MANUAL, LLM }

@Entity(tableName = "food_entry", indices = [Index("date")])
data class FoodEntry(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val date: LocalDate,
    val name: String,
    val calories: Int,
    val source: EntrySource,
    val createdAt: Instant,
)

@Fts4(contentEntity = FoodEntry::class, tokenizer = FtsOptions.TOKENIZER_UNICODE61)
@Entity(tableName = "food_entry_fts")
data class FoodEntryFts(val name: String)

@Entity(tableName = "fast_day")
data class FastDay(@PrimaryKey val date: LocalDate)

@Entity(tableName = "calorie_goal")
data class CalorieGoal(@PrimaryKey val effectiveFrom: LocalDate, val calories: Int)

@Entity(tableName = "weight_entry")
data class WeightEntry(@PrimaryKey val date: LocalDate, val weightLb: Double)

@Entity(tableName = "hidden_suggestion")
data class HiddenSuggestion(@PrimaryKey val normalizedName: String)

data class DateTotal(val date: LocalDate, val calories: Int, val entryCount: Int)
