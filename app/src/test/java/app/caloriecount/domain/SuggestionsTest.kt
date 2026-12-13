package app.caloriecount.domain

import app.caloriecount.data.db.EntrySource
import app.caloriecount.data.db.FoodEntry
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
        assertEquals(210, r[0].calories)
        assertEquals(2, r[0].useCount)
        assertEquals(dec10, r[0].lastUsed)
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
}
