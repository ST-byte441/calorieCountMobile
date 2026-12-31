package app.caloriecount.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import app.caloriecount.domain.DEFAULT_GROUPS
import app.caloriecount.domain.ORIGINAL_TAGS
import app.caloriecount.domain.inShownOrder
import app.caloriecount.domain.originalGroupName

@Database(
    version = 6,
    exportSchema = true,
    entities = [
        FoodEntry::class,
        FoodEntryFts::class,
        FoodFolder::class,
        FoodTag::class,
        FoodTagGroup::class,
        FastDay::class,
        CalorieGoal::class,
        WeightLog::class,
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

/** Adds the default groups, in an empty table. The group at index i gets the id i + 1. */
private fun SupportSQLiteDatabase.insertDefaultGroups() {
    DEFAULT_GROUPS.forEachIndexed { i, g ->
        execSQL("INSERT INTO food_tag_group (id, name, position) VALUES (?, ?, ?)", arrayOf<Any>(i + 1L, g.name, i))
    }
}

private fun SupportSQLiteDatabase.insertDefaultGroupsAndTags() {
    insertDefaultGroups()
    var position = 0
    DEFAULT_GROUPS.forEachIndexed { i, g ->
        for ((emoji, name) in g.tags) {
            execSQL("INSERT INTO food_tag (emoji, name, position, groupId) VALUES (?, ?, ?, ?)", arrayOf<Any>(emoji, name, position++, i + 1L))
        }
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
        ORIGINAL_TAGS.forEachIndexed { i, (emoji, name) ->
            db.execSQL("INSERT INTO food_tag (emoji, name, position) VALUES (?, ?, ?)", arrayOf<Any>(emoji, name, i))
        }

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

/** Several weigh-ins per day, each with an optional time. Every old weight becomes one untimed weigh-in. */
val MIGRATION_4_5 = object : Migration(4, 5) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `weight_log` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`date` INTEGER NOT NULL, `minuteOfDay` INTEGER, `weightLb` REAL NOT NULL)",
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_weight_log_date` ON `weight_log` (`date`)")
        db.execSQL("INSERT INTO weight_log (date, minuteOfDay, weightLb) SELECT date, NULL, weightLb FROM weight_entry ORDER BY date")
        db.execSQL("DROP TABLE weight_entry")
    }
}

/** Adds tag groups. The original tags go to their default groups; any other tag may be the owner's own, so it goes to Other. */
val MIGRATION_5_6 = object : Migration(5, 6) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `food_tag_group` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`name` TEXT NOT NULL, `position` INTEGER NOT NULL)",
        )
        db.execSQL("ALTER TABLE food_tag ADD COLUMN groupId INTEGER")
        db.insertDefaultGroups()
        val groups = DEFAULT_GROUPS.mapIndexed { i, g -> FoodTagGroup(i + 1L, g.name, i) }
        val tags = mutableListOf<FoodTag>()
        db.query("SELECT id, emoji, name, position FROM food_tag").use { c ->
            while (c.moveToNext()) {
                val name = c.getString(2)
                val group = originalGroupName(name)
                tags += FoodTag(c.getLong(0), c.getString(1), name, c.getInt(3), groups.firstOrNull { it.name == group }?.id)
            }
        }
        for (t in inShownOrder(tags, groups)) {
            db.execSQL("UPDATE food_tag SET position = ?, groupId = ? WHERE id = ?", arrayOf<Any?>(t.position, t.groupId, t.id))
        }
    }
}

fun buildDatabase(context: Context): AppDatabase =
    Room.databaseBuilder(context.applicationContext, AppDatabase::class.java, "calories.db")
        .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6)
        .addCallback(object : RoomDatabase.Callback() {
            override fun onCreate(db: SupportSQLiteDatabase) = db.insertDefaultGroupsAndTags()
        })
        .build()
