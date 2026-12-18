package app.caloriecount.ui.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.ui.graphics.Color

private val Plum = Color(0xFF17131F)
private val Ink = Color(0xFFF1ECF8)
private val MutedInk = Color(0xFFB3A9C2)
private val Accent = Color(0xFFC4A5F5)
private val Selected = Color(0xFF3A2B58)

private val colors = darkColorScheme(
    primary = Accent, onPrimary = Color(0xFF26124A), primaryContainer = Selected, onPrimaryContainer = Ink,
    inversePrimary = Color(0xFF5B2A9D),
    secondary = MutedInk, onSecondary = Plum, secondaryContainer = Selected, onSecondaryContainer = Ink,
    tertiary = Color(0xFFF0CE7A), onTertiary = Color(0xFF3D2800),
    tertiaryContainer = Color(0xFF4A3512), onTertiaryContainer = Color(0xFFFFDDB0),
    background = Plum, onBackground = Ink, surface = Plum, onSurface = Ink,
    surfaceVariant = Color(0xFF312A40), onSurfaceVariant = MutedInk, surfaceTint = Accent,
    inverseSurface = Color(0xFFEDE6F7), inverseOnSurface = Color(0xFF2A2338),
    error = Color(0xFFFF8A78), onError = Color(0xFF4A0F08), errorContainer = Color(0xFF5A1F18), onErrorContainer = Color(0xFFFFDAD4),
    outline = Color(0xFF8F78B8), outlineVariant = Color(0xFF352E42),
    surfaceBright = Color(0xFF262033), surfaceDim = Color(0xFF312A40),
    surfaceContainerLowest = Color(0xFF110E17), surfaceContainerLow = Color(0xFF1E1928), surfaceContainer = Color(0xFF1E1928),
    surfaceContainerHigh = Color(0xFF262033), surfaceContainerHighest = Color(0xFF312A40),
)

/** The dark version of [LightTheme]: very dark plum with a pale lavender accent. */
val DarkTheme = AppTheme(
    colors = colors, typography = FigtreeTypography, shapes = AppShapes,
    style = AppStyle(
        background = Background(Plum), totals = TotalsStyle.Plain, rows = RowStyle.Divided,
        amount = AmountStyle.OUTLINED_PILL, rowAction = RowAction.TRASH,
        addButton = Fill(Accent), arrowButton = Color(0xFF2A2435), progressBar = Fill(Accent), progressTrack = Color(0xFF352C47),
        folderHeader = Color(0xFF2B2140), folderLine = Color(0xFF7D62AB),
    ),
    isDark = true,
)
