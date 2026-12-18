package app.caloriecount.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import app.caloriecount.domain.TimeOfDay

/** How the Weight tab looks in a theme. */
@Immutable
data class WeightStyle(
    /** One for each time of day. */
    val skies: Map<TimeOfDay, SkyPalette>,
    val scale: ScaleStyle,
    /** Behind each weigh-in, letting the sky show through a little. */
    val row: Color,
    /** Over [row] for a moment after saving. */
    val savedRow: Color,
)

/** The gradient runs from [top] to [bottom]. */
@Immutable
data class SkyPalette(
    val top: Color,
    val bottom: Color,
    val farHill: Color,
    val midHill: Color,
    val nearHill: Color,
    val arc: Color,
    val sun: Color,
    /** The soft light around the sun or moon. */
    val glow: Color,
)

@Immutable
data class ScaleStyle(val platform: Color, val edge: Color, val footPad: Color, val display: Color)

internal val DaySun = Color(0xFFF6C443)
internal val SunriseSun = Color(0xFFFFC94A)
internal val SunsetSun = Color(0xFFD9433A)

// Sampled from the "layered sky" mockup: an orange morning, a yellow midday, a blue-lilac afternoon, a pink sunset and a
// purple night.
val PastelSkies: Map<TimeOfDay, SkyPalette> = mapOf(
    TimeOfDay.SUNRISE to SkyPalette(
        Color(0xFFFEDCBE), Color(0xFFFEF0F3), Color(0xFFFEDCC0), Color(0xFFFDD0BC), Color(0xFFFEDFCF),
        Color(0xFFD7B09E), sun = SunriseSun, glow = Color(0xFFFFE6B0),
    ),
    TimeOfDay.MIDDAY to SkyPalette(
        Color(0xFFFDEFC6), Color(0xFFFAEEF6), Color(0xFFF6E4CC), Color(0xFFF1DCCB), Color(0xFFF3E3DA),
        Color(0xFFCDB695), sun = DaySun, glow = Color(0xFFFFF8DE),
    ),
    TimeOfDay.AFTERNOON to SkyPalette(
        Color(0xFFD2D8FB), Color(0xFFECEBFD), Color(0xFFCDD3F8), Color(0xFFC3CAF5), Color(0xFFC9CFF6),
        Color(0xFF9EA5DA), sun = DaySun, glow = Color(0xFFF2F3FF),
    ),
    TimeOfDay.SUNSET to SkyPalette(
        Color(0xFFF6CAE2), Color(0xFFF7E6F8), Color(0xFFEDC6E2), Color(0xFFE1BEE9), Color(0xFFE5C4EB),
        Color(0xFFC691B7), sun = SunsetSun, glow = Color(0xFFFFE3DC),
    ),
    TimeOfDay.NIGHT to SkyPalette(
        Color(0xFFBBA8EE), Color(0xFFEEE4FD), Color(0xFFC3B0EF), Color(0xFFB5A4EA), Color(0xFFC9B8F1),
        Color(0xFF8F7BCB), sun = DaySun, glow = Color(0xFFF4DEFD),
    ),
)

/** "Tap the scale to log": [accent] where it's easy to read over [sky], otherwise [text]. */
internal fun captionColor(accent: Color, text: Color, sky: SkyPalette): Color {
    fun readable(on: Color): Boolean {
        val (light, dark) = listOf(accent.luminance(), on.luminance()).sortedDescending()
        return (light + 0.05f) / (dark + 0.05f) >= 4.5f
    }
    return if (readable(sky.nearHill) && readable(sky.bottom)) accent else text
}
