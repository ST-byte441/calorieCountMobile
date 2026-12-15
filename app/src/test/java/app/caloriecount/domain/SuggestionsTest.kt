package app.caloriecount.domain

import app.caloriecount.data.db.EntrySource
import app.caloriecount.data.db.FoodEntry
import app.caloriecount.data.db.withServing
import org.junit.Assert.*
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

class SuggestionsTest {
    private val dec1 = LocalDate.of(2026, 12, 1)
    private val dec10 = LocalDate.of(2026, 12, 10)
    private val dec12 = LocalDate.of(2026, 12, 12)
    private var nextId = 1L

    private fun e(name: String, cal: Int, date: LocalDate) =
        FoodEntry(nextId++, date, name, cal, EntrySource.MANUAL, Instant.ofEpochSecond(nextId))

    @Test fun normalizeNameTrimsLowercasesCollapses() {
        assertEquals("latte, 16 fl oz", normalizeName("  Latte,  16 FL oz "))
    }

    @Test fun ftsQueryHandlesSpecialCharacters() {
        assertEquals("lat*", toFtsQuery("lat"))
        assertEquals("iced* lat*", toFtsQuery("iced lat"))
        assertNull(toFtsQuery("\"*-"))
        assertNull(toFtsQuery("l"))
        assertEquals("café*", toFtsQuery("café"))
        assertEquals("o* brien*", toFtsQuery("o'brien"))
    }

    @Test fun mostRecentCaloriesWin() {
        val r = buildSuggestions(
            listOf(e("Latte, 16 fl oz", 190, dec1), e("Latte, 16 fl oz", 210, dec10)),
            emptySet(), null, dec12, 5,
        )
        assertEquals(1, r.size)
        assertEquals(Serving(210), r[0].serving)
        assertEquals(2, r[0].useCount)
        assertEquals(dec10, r[0].lastUsed)
    }

    private fun suggested(serving: Serving) =
        buildSuggestions(listOf(e("Food", 0, dec1).withServing(serving)), emptySet(), null, dec12, 5).single().serving

    @Test fun labelFoodKeepsLastAmount() = assertEquals(Serving(500, 4.0, 5.0), suggested(Serving(500, 4.0, 5.0)))

    @Test fun plainFoodStartsAtOne() {
        val s = suggested(Serving(5, 1.0, 2.0))
        assertEquals(Serving(5), s)
        assertEquals(5, s.total)
    }

    /** One whole unit of this would be over the calorie limit. */
    @Test fun keepsLastAmountWhenOneIsTooMuch() = assertEquals(Serving(20000, 0.5, 0.5), suggested(Serving(20000, 0.5, 0.5)))

    /** Only an edited backup can hold such an entry, and it can't be added again. */
    @Test fun foodsOverTheCalorieLimitAreLeftOut() {
        val r = buildSuggestions(listOf(e("Feast", 25000, dec10), e("Bagel", 300, dec1)), emptySet(), null, dec12, 5)
        assertEquals(listOf("Bagel"), r.map { it.name })
    }

    @Test fun portionsStaySeparate() {
        val r = buildSuggestions(
            listOf(e("Latte, 16 fl oz", 190, dec1), e("Latte, 12 fl oz", 150, dec1)),
            emptySet(), null, dec12, 5,
        )
        assertEquals(2, r.size)
    }

    @Test fun hiddenExcluded() {
        val r = buildSuggestions(
            listOf(e("Latte, 16 fl oz", 190, dec1), e("Bagel", 300, dec1)),
            setOf("latte, 16 fl oz"), null, dec12, 5,
        )
        assertEquals(listOf("Bagel"), r.map { it.name })
    }

    @Test fun prefixMatchesRankFirst() {
        val entries = listOf(e("Latte, 16 fl oz", 190, dec12)) + List(10) { e("Iced latte", 150, dec12) }
        val r = buildSuggestions(entries, emptySet(), "lat", dec12, 5)
        assertEquals("Latte, 16 fl oz", r[0].name)
        assertEquals("Iced latte", r[1].name)
    }

    @Test fun limitApplies() {
        val entries = List(10) { e("Food $it", 100, dec12) }
        assertEquals(3, buildSuggestions(entries, emptySet(), null, dec12, 3).size)
    }

    @Test fun suggestionCarriesNewestTag() {
        val r = buildSuggestions(
            listOf(e("Latte", 190, dec1).copy(tagId = 1), e("Latte", 190, dec10).copy(tagId = 2), e("Latte", 190, dec1).copy(tagId = 3)),
            emptySet(), null, dec12, 5,
        )
        assertEquals(2L, r.single().tagId)
    }
}
