package app.caloriecount.ui.theme

import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.math.pow
import kotlin.math.sqrt

internal val allThemes = mapOf(
    "Light" to LightTheme, "Dark" to DarkTheme, "Lavender" to LavenderTheme, "Warm" to WarmTheme, "Glass" to GlassTheme,
)

/** Every color a screen's own background can have. */
internal val AppTheme.backdrops: List<Color>
    get() = listOf(style.background.base) + style.background.glows.map { it.color.compositeOver(style.background.base) }

internal fun contrast(a: Color, b: Color): Double {
    val (light, dark) = listOf(a.luminance(), b.luminance()).sortedDescending()
    return (light + 0.05) / (dark + 0.05)
}

/** Collects every pair under 4.5:1, so one run shows them all. */
internal class Readable {
    private val failures = mutableListOf<String>()
    fun check(what: String, text: Color, on: Color) {
        val c = contrast(text.compositeOver(on), on)
        if (c < 4.5) failures += "$what: %.2f".format(c)
    }
    fun assertAll() = assertTrue(failures.joinToString("\n"), failures.isEmpty())
}

@RunWith(RobolectricTestRunner::class)
class ThemeContrastTest {
    @Test fun textIsReadable() {
        val r = Readable()
        for ((name, theme) in allThemes) {
            val c = theme.colors
            val cards = (theme.style.rows as? RowStyle.Cards)?.let { cards -> theme.backdrops.map { cards.fill.compositeOver(it) } }.orEmpty()
            val surfaces = theme.backdrops + cards + c.surface + c.surfaceContainerLow + c.surfaceContainer + c.surfaceContainerHigh
            for (s in surfaces) {
                r.check("$name text on $s", c.onSurface, s)
                r.check("$name secondary text on $s", c.onSurfaceVariant, s)
                r.check("$name accent on $s", c.primary, s)
                r.check("$name error on $s", c.error, s)
            }
            for (s in theme.backdrops.map { theme.style.folderHeader.compositeOver(it) }) {
                r.check("$name text on a folder", c.onSurface, s)
                r.check("$name secondary text on a folder", c.onSurfaceVariant, s)
            }
            r.check("$name text on a selected tab", c.onSecondaryContainer, c.secondaryContainer)
            r.check("$name accent on a selected tab", c.primary, c.secondaryContainer)
            r.check("$name text on a button", c.onPrimary, c.primary)
            r.check("$name text on an error button", c.onError, c.error)
            r.check("$name text on an error card", c.onErrorContainer, c.errorContainer)
            r.check("$name text on a fast day", c.onTertiaryContainer, c.tertiaryContainer)
            r.check("$name snackbar", c.inverseOnSurface, c.inverseSurface)
            r.check("$name snackbar action", c.inversePrimary, c.inverseSurface)
        }
        r.assertAll()
    }

    @Test fun totalsCardIsReadable() {
        val r = Readable()
        for ((name, theme) in allThemes) {
            val card = theme.style.totals as? TotalsStyle.Card ?: continue
            for (backdrop in theme.backdrops) for (fill in card.fill.colors.map { it.compositeOver(backdrop) }) {
                r.check("$name total", card.content, fill)
                r.check("$name remaining", card.remaining, fill)
                r.check("$name total when over", card.over, fill)
            }
        }
        r.assertAll()
    }

    @Test fun addButtonIsReadable() {
        val r = Readable()
        for ((name, theme) in allThemes) theme.style.addButton.colors.forEach { r.check("$name add button", theme.colors.onPrimary, it) }
        r.assertAll()
    }

    @Test fun skyTextIsReadable() {
        val r = Readable()
        for ((name, theme) in allThemes) for ((time, sky) in theme.style.weight.skies) {
            val c = theme.colors
            val weight = theme.style.weight
            r.check("$name $time date", c.onSurface, sky.top)
            r.check("$name $time text on the hills", c.onSurface, sky.nearHill)
            for (on in listOf(sky.nearHill, sky.bottom)) r.check("$name $time caption", captionColor(c.primary, c.onSurface, sky), on)
            for (on in listOf(sky.nearHill, sky.bottom)) {
                val row = weight.row.compositeOver(on)
                r.check("$name $time weigh-in", c.onSurface, row)
                r.check("$name $time saved weigh-in", c.onSurface, weight.savedRow.compositeOver(row))
            }
        }
        r.assertAll()
    }

    @Test fun lightKeepsItsCaptionColor() {
        for ((time, sky) in LightTheme.style.weight.skies) {
            assertEquals("$time", LightTheme.colors.primary, captionColor(LightTheme.colors.primary, LightTheme.colors.onSurface, sky))
        }
    }

    @Test fun calendarDaysLookDifferent() {
        fun distance(a: Color, b: Color) = sqrt((a.red - b.red).pow(2) + (a.green - b.green).pow(2) + (a.blue - b.blue).pow(2))
        for ((name, theme) in allThemes) {
            val (logged, fast, missed) = with(theme.colors) { listOf(primary, tertiary, error) }
            for ((a, b) in listOf(logged to fast, fast to missed, missed to logged)) {
                assertTrue("$name: $a and $b are ${distance(a, b)} apart", distance(a, b) >= 0.25f)
            }
        }
    }

    @Test fun lightIsUnchanged() {
        val c = LightTheme.colors
        assertEquals(Color(0xFF5B2A9D), c.primary)
        assertEquals(Color(0xFFFDFCFE), c.surface)
        assertEquals(Color(0xFFF0E8FB), c.secondaryContainer)
        assertEquals(Color(0xFFF0E8FB), LightTheme.style.folderHeader)
    }

    /** Material's default lavender must not show up in any theme. */
    @Test fun noDefaultMaterialColorsLeft() {
        val d = lightColorScheme()
        for ((name, theme) in allThemes) {
            val c = theme.colors
            assertNotEquals(name, d.primary, c.primary)
            assertNotEquals(name, d.surface, c.surface)
            assertNotEquals(name, d.secondaryContainer, c.secondaryContainer)
            assertNotEquals(name, d.tertiaryContainer, c.tertiaryContainer)
            assertNotEquals(name, d.surfaceContainer, c.surfaceContainer)
            assertNotEquals(name, d.surfaceContainerHigh, c.surfaceContainerHigh)
        }
    }
}
