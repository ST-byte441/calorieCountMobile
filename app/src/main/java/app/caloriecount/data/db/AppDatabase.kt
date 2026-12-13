package app.caloriecount.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters

@Database(
    version = 1,
    exportSchema = true,
    entities = [
        FoodEntry::class,
        FoodEntryFts::class,
        FastDay::class,
        CalorieGoal::class,
        WeightEntry::class,
        HiddenSuggestion::class,
    ],
)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun foodDao(): FoodDao
    abstract fun fastDayDao(): FastDayDao
    abstract fun goalDao(): GoalDao
    abstract fun weightDao(): WeightDao
    abstract fun suggestionDao(): SuggestionDao
}

fun buildDatabase(context: Context): AppDatabase =
    Room.databaseBuilder(context.applicationContext, AppDatabase::class.java, "calories.db").build()
