package app.caloriecount.ui.theme

import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color

private val Mist = Color(0xFFF1E9FB)
private val Ink = Color(0xFF22143C)
private val MutedInk = Color(0xFF5E5373)
private val Accent = Color(0xFF5F3F96)
private val Button = Color(0xFF7652AD)
private val Selected = Color(0xFFD8C6F3)

private val colors = lightColorScheme(
    primary = Accent, onPrimary = Color(0xFFFFFFFF), primaryContainer = Selected, onPrimaryContainer = Ink,
    inversePrimary = Color(0xFFD3BCF5),
    secondary = MutedInk, onSecondary = Mist, secondaryContainer = Selected, onSecondaryContainer = Ink,
    tertiary = Color(0xFF8A5A00), onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFFFE9C2), onTertiaryContainer = Color(0xFF3D2800),
    background = Mist, onBackground = Ink, surface = Mist, onSurface = Ink,
    surfaceVariant = Color(0xFFE6DAF6), onSurfaceVariant = MutedInk, surfaceTint = Accent,
    inverseSurface = Color(0xFF22143C), inverseOnSurface = Color(0xFFF8F3FE),
    error = Color(0xFFA81E17), onError = Color(0xFFFFFFFF), errorContainer = Color(0xFFFBE3E1), onErrorContainer = Color(0xFF5C1410),
    outline = Color(0xFF8F72BD), outlineVariant = Color(0xFFCFBFE6),
    surfaceBright = Color(0xFFFFFFFF), surfaceDim = Color(0xFFE6DAF6),
    surfaceContainerLowest = Color(0xFFFFFFFF), surfaceContainerLow = Color(0xFFF8F3FE), surfaceContainer = Color(0xFFECE2F9),
    surfaceContainerHigh = Color(0xFFFFFFFF), surfaceContainerHighest = Color(0xFFE6DAF6),
)

/** Lavender with a filled purple totals card and white food cards. */
val LavenderTheme = AppTheme(
    colors = colors, typography = FigtreeTypography, shapes = AppShapes,
    style = AppStyle(
        background = Background(Mist),
        totals = TotalsStyle.Card(
            fill = Fill(Button), content = Color.White, remaining = Color.White, bar = Fill(Color.White), track = Color(0xFFA58BCB), over = Color(0xFFFFE3DF),
        ),
        rows = RowStyle.Cards(Color.White), amount = AmountStyle.TONAL_BUTTONS, rowAction = RowAction.MENU,
        addButton = Fill(Button), arrowButton = Color(0xFFDFD2F2), progressBar = Fill(Accent), progressTrack = Color(0xFFA58BCB),
        folderHeader = Color(0xFFDFD0F5), folderLine = Color(0xFFA98AD6),
        weight = WeightStyle(
            PastelSkies, ScaleStyle(Color(0xFFE3D4F7), Color(0xFFA98AD6), Color(0xFFCDB8EC), Color(0xFF21182E)),
            row = Color.White.copy(alpha = 0.72f), savedRow = Color(0xFFD7F0DE),
        ),
    ),
)
