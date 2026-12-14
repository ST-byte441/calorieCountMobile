package app.caloriecount.data.db

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.caloriecount.domain.Serving
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.time.Instant
import java.time.LocalDate

@RunWith(AndroidJUnit4::class)
class MigrationTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val date = LocalDate.of(2026, 12, 12)
    private val created = Instant.parse("2026-12-12T08:00:00Z")

    /** Builds the database exactly as the app did at schema [version], from the exported schema. */
    private fun create(version: Int, fill: (SQLiteDatabase) -> Unit) {
        val schema = Json.parseToJsonElement(File("schemas/app.caloriecount.data.db.AppDatabase/$version.json").readText())
            .jsonObject["database"]!!.jsonObject
        val file = context.getDatabasePath("calories.db")
        file.parentFile!!.mkdirs()
        SQLiteDatabase.openOrCreateDatabase(file, null).use { db ->
            for (entity in schema["entities"]!!.jsonArray.map { it.jsonObject }) {
                val table = entity["tableName"]!!.jsonPrimitive.content
                val sql = mutableListOf(entity["createSql"]!!.jsonPrimitive.content)
                entity["indices"]?.jsonArray?.mapTo(sql) { it.jsonObject["createSql"]!!.jsonPrimitive.content }
                entity["contentSyncTriggers"]?.jsonArray?.mapTo(sql) { it.jsonPrimitive.content }
                sql.forEach { db.execSQL(it.replace("\${TABLE_NAME}", table)) }
            }
            schema["setupQueries"]!!.jsonArray.forEach { db.execSQL(it.jsonPrimitive.content) }
            db.version = version
            fill(db)
        }
    }

    private fun SQLiteDatabase.insertV1(id: Long, name: String, calories: Int, source: String) = execSQL(
        "INSERT INTO food_entry (id, date, name, calories, source, createdAt) VALUES (?, ?, ?, ?, ?, ?)",
        arrayOf<Any>(id, date.toEpochDay(), name, calories, source, created.toEpochMilli()),
    )

    @Test fun version1DataSurvives() = runTest {
        create(1) {
            it.insertV1(3, "Pepperoni pizza, 2 slices", 570, "LLM")
            it.insertV1(7, "Coffee", 5, "MANUAL")
        }
        val db = buildDatabase(context)
        try {
            val pizza = FoodEntry(3, date, "Pepperoni pizza, 2 slices", 570, EntrySource.LLM, created, 570, 1.0, 1.0, folderId = null)
            val coffee = FoodEntry(7, date, "Coffee", 5, EntrySource.MANUAL, created, 5, 1.0, 1.0)
            assertEquals(listOf(pizza, coffee), db.foodDao().all())
            assertEquals(575, db.foodDao().observeTotalsBetween(date, date).first().single().calories)
            assertEquals(listOf(pizza), db.suggestionDao().matchingEntries("pepp*"))
            val tea = FoodEntry(0, date, "Tea", 2, EntrySource.MANUAL, created).withServing(Serving(2, 1.0, 3.0))
            val id = db.foodDao().insertAll(listOf(tea)).single()
            assertEquals(listOf(tea.copy(id = id)), db.suggestionDao().matchingEntries("tea*"))
        } finally {
            db.close()
        }
    }

    @Test fun version2DataSurvives() = runTest {
        create(2) {
            it.execSQL(
                "INSERT INTO food_entry (id, date, name, calories, source, createdAt, labelCalories, labelPer, amount, portion) VALUES " +
                    "(3, ${date.toEpochDay()}, 'Dumplings', 1250, 'MANUAL', ${created.toEpochMilli()}, 500, 4, 10, 5), " +
                    "(7, ${date.toEpochDay()}, 'Coffee', 5, 'LLM', ${created.toEpochMilli()}, 5, 1, 1, 1)",
            )
        }
        val db = buildDatabase(context)
        try {
            val dumplings = FoodEntry(3, date, "Dumplings", 1250, EntrySource.MANUAL, created, 500, 4.0, 10.0, 5.0, null)
            val coffee = FoodEntry(7, date, "Coffee", 5, EntrySource.LLM, created)
            assertEquals(listOf(dumplings, coffee), db.foodDao().all())
            assertEquals(listOf(dumplings), db.suggestionDao().matchingEntries("dump*"))
            assertEquals(listOf(coffee), db.suggestionDao().matchingEntries("coff*"))
            val folder = FoodFolder(0, date, "Lunch", created)
            val id = db.folderDao().insert(folder)
            assertEquals(listOf(folder.copy(id = id)), db.folderDao().all())
        } finally {
            db.close()
        }
    }
}
