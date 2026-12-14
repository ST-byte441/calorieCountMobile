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

    /** Builds the database exactly as app versions 1.0 to 1.2 did, from the exported schema. */
    private fun createVersion1(fill: (SQLiteDatabase) -> Unit) {
        val schema = Json.parseToJsonElement(File("schemas/app.caloriecount.data.db.AppDatabase/1.json").readText())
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
            db.version = 1
            fill(db)
        }
    }

    private fun SQLiteDatabase.insertV1(id: Long, name: String, calories: Int, source: String) = execSQL(
        "INSERT INTO food_entry (id, date, name, calories, source, createdAt) VALUES (?, ?, ?, ?, ?, ?)",
        arrayOf<Any>(id, date.toEpochDay(), name, calories, source, created.toEpochMilli()),
    )

    @Test fun version1DataSurvives() = runTest {
        createVersion1 {
            it.insertV1(3, "Pepperoni pizza, 2 slices", 570, "LLM")
            it.insertV1(7, "Coffee", 5, "MANUAL")
        }
        val db = buildDatabase(context)
        try {
            val pizza = FoodEntry(3, date, "Pepperoni pizza, 2 slices", 570, EntrySource.LLM, created, 570, 1.0, 1.0)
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
}
