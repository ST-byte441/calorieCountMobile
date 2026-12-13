package app.caloriecount.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import java.time.LocalDate

@Dao
interface SuggestionDao {
    @Query(
        "SELECT food_entry.* FROM food_entry " +
            "JOIN food_entry_fts ON food_entry.id = food_entry_fts.rowid " +
            "WHERE food_entry_fts MATCH :ftsQuery",
    )
    suspend fun matchingEntries(ftsQuery: String): List<FoodEntry>

    @Query("SELECT * FROM food_entry WHERE date >= :since ORDER BY date, id")
    suspend fun entriesSince(since: LocalDate): List<FoodEntry>

    @Query("SELECT normalizedName FROM hidden_suggestion")
    suspend fun hiddenNames(): List<String>

    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun hide(h: HiddenSuggestion)

    @Query("SELECT * FROM hidden_suggestion ORDER BY normalizedName")
    suspend fun allHidden(): List<HiddenSuggestion>

    @Query("DELETE FROM hidden_suggestion")
    suspend fun deleteAllHidden()

    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insertAllHidden(h: List<HiddenSuggestion>)
}
