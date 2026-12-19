package app.caloriecount.ui.theme

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor

/** A whole look for the app. Screens read it through [MaterialTheme] and [LocalAppStyle], and never ask which theme it is. */
@Immutable
data class AppTheme(
    val colors: ColorScheme,
    val typography: Typography,
    val shapes: Shapes,
    val style: AppStyle,
    /** Light text on a dark background, so the phone's status bar icons must be light too. */
    val isDark: Boolean = false,
)

/** One color, or several running left to right. */
@Immutable
data class Fill(val colors: List<Color>) {
    constructor(color: Color) : this(listOf(color))

    val brush: Brush get() = if (colors.size == 1) SolidColor(colors.single()) else Brush.horizontalGradient(colors)
}

/** The parts of a look that Material has no place for. */
@Immutable
data class AppStyle(
    /** Drawn behind every screen. */
    val background: Background,
    val totals: TotalsStyle,
    val rows: RowStyle,
    val amount: AmountStyle,
    val rowAction: RowAction,
    val addButton: Fill,
    val arrowButton: Color,
    val progressBar: Fill,
    val progressTrack: Color,
    val folderHeader: Color,
    /** The line beside the foods in an open folder. */
    val folderLine: Color,
    /** Makes cards, tiles and bars see-through; null draws them plain. See [panel]. */
    val glass: Glass? = null,
    /** The bottom bar's outline. */
    val barShape: Shape = RectangleShape,
    val weight: WeightStyle,
)

/** The day's total, goal and progress bar. */
@Immutable
sealed interface TotalsStyle {
    /** On the screen's own background, with a divider below. */
    data object Plain : TotalsStyle

    /** [remaining] is for what's left. [over] replaces it, [content] and [bar] when the day is over its goal. */
    data class Card(val fill: Fill, val content: Color, val remaining: Color, val bar: Fill, val track: Color, val over: Color) : TotalsStyle
}

/** Food rows. */
@Immutable
sealed interface RowStyle {
    data object Divided : RowStyle
    data class Cards(val fill: Color) : RowStyle
}

enum class AmountStyle { OUTLINED_PILL, TONAL_BUTTONS }

/** How a food row offers Delete: on its own, or in a menu with Edit and Move to folder. */
enum class RowAction { TRASH, MENU }

val LocalAppStyle: ProvidableCompositionLocal<AppStyle> = staticCompositionLocalOf { LightTheme.style }

/** Applies [theme] and draws its background behind [content]. */
@Composable
fun CalorieTheme(theme: AppTheme = LightTheme, content: @Composable () -> Unit) {
    MaterialTheme(theme.colors, theme.shapes, theme.typography) {
        CompositionLocalProvider(LocalAppStyle provides theme.style, LocalContentColor provides theme.colors.onBackground) {
            Box(Modifier.fillMaxSize().themeBackground(theme.style.background)) { content() }
        }
    }
}
