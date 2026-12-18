package app.caloriecount.ui.theme

import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class CompactModernTest {
    private fun contrast(a: Color, b: Color): Double {
        val (light, dark) = listOf(a.luminance(), b.luminance()).sortedDescending()
        return (light + 0.05) / (dark + 0.05)
    }

    @Test fun textContrastIsAtLeast4_5() {
        val c = CompactModern.colors
        val pairs = listOf(
            c.onSurface to c.surface, c.onSurfaceVariant to c.surface, c.primary to c.surface, c.error to c.surface,
            c.onPrimary to c.primary, c.onSurface to c.secondaryContainer, c.primary to c.secondaryContainer,
            c.onSurfaceVariant to c.surfaceContainerHigh, c.onErrorContainer to c.errorContainer,
            c.onTertiaryContainer to c.tertiaryContainer, c.onError to c.error,
        )
        pairs.forEach { (text, on) -> assertTrue("$text on $on", contrast(text, on) >= 4.5) }
    }

    /** Material's default lavender must not show up on any tab. */
    @Test fun noDefaultMaterialColorsLeft() {
        val d = lightColorScheme()
        val c = CompactModern.colors
        assertNotEquals(d.primary, c.primary)
        assertNotEquals(d.surface, c.surface)
        assertNotEquals(d.secondaryContainer, c.secondaryContainer)
        assertNotEquals(d.tertiaryContainer, c.tertiaryContainer)
        assertNotEquals(d.surfaceContainer, c.surfaceContainer)
        assertNotEquals(d.surfaceContainerHigh, c.surfaceContainerHigh)
    }
}
