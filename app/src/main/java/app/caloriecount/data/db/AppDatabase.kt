package app.caloriecount.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import app.caloriecount.domain.STARTER_TAGS

@Database(
    version = 4,
    exportSchema = true,
    entities = [
        FoodEntry::class,
        FoodEntryFts::class,
        FoodFolder::class,
        FoodTag::class,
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
    abstract fun tagDao(): TagDao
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

private fun SupportSQLiteDatabase.insertStarterTags() {
    STARTER_TAGS.forEachIndexed { i, (emoji, name) ->
        execSQL("INSERT INTO food_tag (emoji, name, position) VALUES (?, ?, ?)", arrayOf<Any>(emoji, name, i))
    }
}

/**
 * Adds list order and food tags. Items are numbered per date by time added: a folder counts as its
 * earliest food, and the foods inside a folder are numbered by time added too.
 */
val MIGRATION_3_4 = object : Migration(3, 4) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE food_entry ADD COLUMN position INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE food_entry ADD COLUMN tagId INTEGER")
        db.execSQL("ALTER TABLE food_folder ADD COLUMN position INTEGER NOT NULL DEFAULT 0")
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `food_tag` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`emoji` TEXT NOT NULL, `name` TEXT NOT NULL, `position` INTEGER NOT NULL)",
        )
        db.insertStarterTags()

        class Food(val id: Long, val date: Long, val createdAt: Long, val folderId: Long?)
        // A top-level unit: a loose food (folder = null) or a folder, keyed by its earliest food.
        class Unit(val date: Long, val createdAt: Long, val id: Long, val folderId: Long?, val foodId: Long)

        val foods = mutableListOf<Food>()
        db.query("SELECT id, date, createdAt, folderId FROM food_entry").use { c ->
            while (c.moveToNext()) {
                foods += Food(c.getLong(0), c.getLong(1), c.getLong(2), if (c.isNull(3)) null else c.getLong(3))
            }
        }
        val byTime = compareBy<Food>({ it.createdAt }, { it.id })
        val units = mutableListOf<Unit>()
        for (f in foods.filter { it.folderId == null }) units += Unit(f.date, f.createdAt, f.id, null, f.id)
        for ((folderId, inside) in foods.filter { it.folderId != null }.groupBy { it.folderId }) {
            inside.sortedWith(byTime).forEachIndexed { i, f ->
                db.execSQL("UPDATE food_entry SET position = ? WHERE id = ?", arrayOf<Any>(i, f.id))
            }
            val first = inside.minWith(byTime)
            units += Unit(first.date, first.createdAt, first.id, folderId, first.id)
        }
        for ((_, day) in units.groupBy { it.date }) {
            day.sortedWith(compareBy({ it.createdAt }, { it.id })).forEachIndexed { i, u ->
                if (u.folderId == null) {
                    db.execSQL("UPDATE food_entry SET position = ? WHERE id = ?", arrayOf<Any>(i, u.foodId))
                } else {
                    db.execSQL("UPDATE food_folder SET position = ? WHERE id = ?", arrayOf<Any>(i, u.folderId))
                }
            }
        }
    }
}

fun buildDatabase(context: Context): AppDatabase =
    Room.databaseBuilder(context.applicationContext, AppDatabase::class.java, "calories.db")
        .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
        .addCallback(object : RoomDatabase.Callback() {
            override fun onCreate(db: SupportSQLiteDatabase) = db.insertStarterTags()
        })
        .build()
