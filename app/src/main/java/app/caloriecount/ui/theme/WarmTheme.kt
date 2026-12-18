package app.caloriecount.ui.theme

import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import app.caloriecount.R

private val Cream = Color(0xFFFDF7EF)
private val Ink = Color(0xFF2B1812)
private val MutedInk = Color(0xFF75584C)
private val Accent = Color(0xFF8A4B33)
private val Button = Color(0xFF8F5039)
private val Selected = Color(0xFFF0DCCA)

private val colors = lightColorScheme(
    primary = Accent, onPrimary = Color(0xFFFFFFFF), primaryContainer = Selected, onPrimaryContainer = Ink,
    inversePrimary = Color(0xFFF0BFA6),
    secondary = MutedInk, onSecondary = Cream, secondaryContainer = Selected, onSecondaryContainer = Ink,
    tertiary = Color(0xFF4F6B2E), onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFDDE8C8), onTertiaryContainer = Color(0xFF24330F),
    background = Cream, onBackground = Ink, surface = Cream, onSurface = Ink,
    surfaceVariant = Color(0xFFF0E2D2), onSurfaceVariant = MutedInk, surfaceTint = Accent,
    inverseSurface = Color(0xFF2B1812), inverseOnSurface = Color(0xFFFEFAF4),
    error = Color(0xFFC4161C), onError = Color(0xFFFFFFFF), errorContainer = Color(0xFFFBE3E1), onErrorContainer = Color(0xFF5C1410),
    outline = Color(0xFFA67C64), outlineVariant = Color(0xFFE6D9CB),
    surfaceBright = Color(0xFFF8EDE0), surfaceDim = Color(0xFFF0E2D2),
    surfaceContainerLowest = Color(0xFFFFFFFF), surfaceContainerLow = Color(0xFFFEFAF4), surfaceContainer = Color(0xFFFBF2E7),
    surfaceContainerHigh = Color(0xFFF8EDE0), surfaceContainerHighest = Color(0xFFF0E2D2),
)

/** Source Serif 4 in bold. [size] in sp picks the letter shapes drawn for that size. */
@OptIn(ExperimentalTextApi::class)
private fun serif(size: Float) = FontFamily(
    Font(
        R.font.source_serif, FontWeight.Bold,
        variationSettings = FontVariation.Settings(FontVariation.weight(700), FontVariation.Setting("opsz", size)),
    ),
)

private val SerifHeadings = FigtreeTypography.run {
    fun TextStyle.serif() = copy(fontFamily = serif(fontSize.value), fontWeight = FontWeight.Bold)
    copy(headlineMedium = headlineMedium.serif(), titleLarge = titleLarge.serif())
}
/** Cream and brown, with serif headings. Over goal is a brighter red and fast days are green, to stand apart from the brown. */
val WarmTheme = AppTheme(
    colors = colors, typography = SerifHeadings, shapes = AppShapes,
    style = AppStyle(
        background = Background(Cream), totals = TotalsStyle.Plain, rows = RowStyle.Divided,
        amount = AmountStyle.TONAL_BUTTONS, rowAction = RowAction.MENU,
        addButton = Fill(Button), arrowButton = Color(0xFFF3E6D8), progressBar = Fill(Accent), progressTrack = Color(0xFFECDCCF),
        folderHeader = Color(0xFFF3E4D5), folderLine = Color(0xFFCFA58C),
    ),
)
