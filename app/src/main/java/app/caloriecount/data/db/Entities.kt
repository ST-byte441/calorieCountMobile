package app.caloriecount.data.db

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Fts4
import androidx.room.FtsOptions
import androidx.room.Index
import androidx.room.PrimaryKey
import app.caloriecount.domain.Serving
import java.time.Instant
import java.time.LocalDate

enum class EntrySource { MANUAL, LLM }

@Entity(tableName = "food_entry", indices = [Index("date")])
data class FoodEntry(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val date: LocalDate,
    val name: String,
    /** The total eaten. Derived from the three label columns: change it through [withServing] only. */
    val calories: Int,
    val source: EntrySource,
    val createdAt: Instant,
    @ColumnInfo(defaultValue = "0") val labelCalories: Int = calories,
    @ColumnInfo(defaultValue = "1") val labelPer: Double = 1.0,
    @ColumnInfo(defaultValue = "1") val amount: Double = 1.0,
    /** What one helping was. Differs from [amount] once repeats are added, and is what suggestions offer again. */
    @ColumnInfo(defaultValue = "1") val portion: Double = amount,
    /** The [FoodFolder] this is in, on the same date; null when it's on its own. */
    val folderId: Long? = null,
    /** Place in its folder, or among the day's top-level items when it's on its own. */
    @ColumnInfo(defaultValue = "0") val position: Int = 0,
    /** The [FoodTag] on this food, if any. */
    val tagId: Long? = null,
)

/** Groups foods of one day. A folder without foods is deleted; FolderRepository keeps these rules. */
@Entity(tableName = "food_folder", indices = [Index("date")])
data class FoodFolder(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val date: LocalDate,
    val name: String,
    val createdAt: Instant,
    /** Place among the day's top-level items. */
    @ColumnInfo(defaultValue = "0") val position: Int = 0,
)

@Entity(tableName = "food_tag")
data class FoodTag(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val emoji: String,
    val name: String,
    /** Place in the whole list as shown: group by group, then tags without a group. TagRepository keeps it so. */
    val position: Int,
    /** The [FoodTagGroup] it's in; null shows it under Other. */
    val groupId: Long? = null,
)

/** A heading tags are listed under, such as Sides. */
@Entity(tableName = "food_tag_group")
data class FoodTagGroup(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val position: Int,
)

val FoodEntry.serving: Serving get() = Serving(labelCalories, labelPer, amount)

fun FoodEntry.withServing(s: Serving): FoodEntry = copy(
    calories = requireNotNull(s.total) { "Calories must be in 0..20000" },
    labelCalories = s.calories, labelPer = s.per, amount = s.amount,
    // Until a repeat is added, changing the amount corrects the helping itself.
    portion = if (portion == amount) s.amount else portion,
)

@Fts4(contentEntity = FoodEntry::class, tokenizer = FtsOptions.TOKENIZER_UNICODE61)
@Entity(tableName = "food_entry_fts")
data class FoodEntryFts(val name: String)

@Entity(tableName = "fast_day")
data class FastDay(@PrimaryKey val date: LocalDate)

@Entity(tableName = "calorie_goal")
data class CalorieGoal(@PrimaryKey val effectiveFrom: LocalDate, val calories: Int)

/** One weigh-in. [minuteOfDay] is the clock time it was saved (0..1439), or null for a backfill with no time. */
@Entity(tableName = "weight_log", indices = [Index("date")])
data class WeightLog(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val date: LocalDate,
    val minuteOfDay: Int?,
    val weightLb: Double,
)

@Entity(tableName = "hidden_suggestion")
data class HiddenSuggestion(@PrimaryKey val normalizedName: String)

data class DateTotal(val date: LocalDate, val calories: Int, val entryCount: Int)
