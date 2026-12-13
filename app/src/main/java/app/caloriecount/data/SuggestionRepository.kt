package app.caloriecount.data

import app.caloriecount.data.db.AppDatabase
import app.caloriecount.data.db.HiddenSuggestion
import app.caloriecount.domain.Suggestion
import app.caloriecount.domain.Today
import app.caloriecount.domain.buildSuggestions
import app.caloriecount.domain.normalizeName
import app.caloriecount.domain.toFtsQuery

open class SuggestionRepository(db: AppDatabase, private val today: Today) {
    private val dao = db.suggestionDao()

    open suspend fun suggest(query: String): List<Suggestion> {
        val fts = toFtsQuery(query) ?: return emptyList()
        return buildSuggestions(dao.matchingEntries(fts), dao.hiddenNames().toSet(), query, today.date(), 5)
    }

    open suspend fun quickAdd(): List<Suggestion> {
        val now = today.date()
        return buildSuggestions(dao.entriesSince(now.minusDays(90)), dao.hiddenNames().toSet(), null, now, 8)
    }

    suspend fun hide(name: String) = dao.hide(HiddenSuggestion(normalizeName(name)))
}
