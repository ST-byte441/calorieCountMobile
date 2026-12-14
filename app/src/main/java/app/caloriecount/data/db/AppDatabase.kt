package app.caloriecount.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    version = 3,
    exportSchema = true,
    entities = [
        FoodEntry::class,
        FoodEntryFts::class,
        FoodFolder::class,
        FastDay::class,
        CalorieGoal::class,
        WeightEntry::class,
        HiddenSuggestion::class,
    ],
)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun foodDao(): FoodDao
    abstract fun folderDao(): FolderDao
    abstract fun fastDayDao(): FastDayDao
    abstract fun goalDao(): GoalDao
    abstract fun weightDao(): WeightDao
    abstract fun suggestionDao(): SuggestionDao
}

/** Adds servings. Older entries become one unit of whatever they describe, with the same calories. */
val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE food_entry ADD COLUMN labelCalories INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE food_entry ADD COLUMN labelPer REAL NOT NULL DEFAULT 1")
        db.execSQL("ALTER TABLE food_entry ADD COLUMN amount REAL NOT NULL DEFAULT 1")
        db.execSQL("ALTER TABLE food_entry ADD COLUMN portion REAL NOT NULL DEFAULT 1")
        db.execSQL("UPDATE food_entry SET labelCalories = calories")
    }
}

/** Adds folders. Older entries start outside any folder. */
val MIGRATION_2_3 = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `food_folder` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`date` INTEGER NOT NULL, `name` TEXT NOT NULL, `createdAt` INTEGER NOT NULL)",
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_food_folder_date` ON `food_folder` (`date`)")
        db.execSQL("ALTER TABLE food_entry ADD COLUMN folderId INTEGER")
    }
}

fun buildDatabase(context: Context): AppDatabase =
    Room.databaseBuilder(context.applicationContext, AppDatabase::class.java, "calories.db")
        .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
        .build()
