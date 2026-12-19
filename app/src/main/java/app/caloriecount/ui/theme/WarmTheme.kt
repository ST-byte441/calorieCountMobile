package app.caloriecount.ui.theme

import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import app.caloriecount.domain.TimeOfDay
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
/** Apricot, cream, taupe, terracotta and cocoa. */
private val BrownSkies: Map<TimeOfDay, SkyPalette> = mapOf(
    TimeOfDay.SUNRISE to SkyPalette(
        Color(0xFFF8D3B0), Color(0xFFFDF0E2), Color(0xFFF3C9A6), Color(0xFFEBBB98), Color(0xFFF3D6BE),
        Color(0xFFB98463), sun = Color(0xFFF5A83C), glow = Color(0xFFFFE6B0),
    ),
    TimeOfDay.MIDDAY to SkyPalette(
        Color(0xFFFAE8C4), Color(0xFFFDF5E8), Color(0xFFF0DDB8), Color(0xFFE6CDA6), Color(0xFFF0DFC6),
        Color(0xFFB8986A), sun = Color(0xFFF0B93A), glow = Color(0xFFFFF8DE),
    ),
    TimeOfDay.AFTERNOON to SkyPalette(
        Color(0xFFE9DCCB), Color(0xFFFAF3EA), Color(0xFFDDCBB5), Color(0xFFD0BAA1), Color(0xFFE2D3C1),
        Color(0xFFA0856B), sun = Color(0xFFE9AC3C), glow = Color(0xFFF2F3FF),
    ),
    TimeOfDay.SUNSET to SkyPalette(
        Color(0xFFEDBBA0), Color(0xFFFAE6DA), Color(0xFFE2A68C), Color(0xFFD39479), Color(0xFFE8C0AB),
        Color(0xFFA9694F), sun = Color(0xFFC93F2C), glow = Color(0xFFFFE3DC),
    ),
    TimeOfDay.NIGHT to SkyPalette(
        Color(0xFFC9AE9C), Color(0xFFEFE2D8), Color(0xFFBC9D89), Color(0xFFAC8B77), Color(0xFFD0B8A8),
        Color(0xFF866653), sun = Color(0xFFF0B93A), glow = Color(0xFFF4DEFD),
    ),
)

/** Cream and brown, with serif headings. Over goal is a brighter red and fast days are green, to stand apart from the brown. */
val WarmTheme = AppTheme(
    colors = colors, typography = SerifHeadings, shapes = AppShapes,
    style = AppStyle(
        background = Background(Cream), totals = TotalsStyle.Plain, rows = RowStyle.Divided,
        amount = AmountStyle.TONAL_BUTTONS, rowAction = RowAction.MENU,
        addButton = Fill(Button), arrowButton = Color(0xFFF3E6D8), progressBar = Fill(Accent), progressTrack = Color(0xFFECDCCF),
        folderHeader = Color(0xFFF3E4D5), folderLine = Color(0xFFCFA58C),
        weight = WeightStyle(
            BrownSkies, ScaleStyle(Color(0xFFFFFFFF), Color(0xFF8A5A44), Color(0xFFE6CDB8), Color(0xFF21182E)),
            row = Color.White.copy(alpha = 0.72f), savedRow = Color(0xFFD7F0DE),
        ),
    ),
)
