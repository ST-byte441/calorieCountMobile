package app.caloriecount.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.caloriecount.R

private val Paper = Color(0xFFFDFCFE)
private val Ink = Color(0xFF1F1235)
private val MutedInk = Color(0xFF5F5870)
private val Purple = Color(0xFF5B2A9D)
private val SoftPurple = Color(0xFFF0E8FB)
private val OverRed = Color(0xFFB3261E)

private val colors = lightColorScheme(
    primary = Purple, onPrimary = Color.White, primaryContainer = SoftPurple, onPrimaryContainer = Ink,
    inversePrimary = Color(0xFFD3BCF5),
    secondary = MutedInk, onSecondary = Color.White, secondaryContainer = SoftPurple, onSecondaryContainer = Ink,
    // Amber, so fast days in the calendar stand apart from purple logged days and red missed ones.
    tertiary = Color(0xFF8A5A00), onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFFE9C2), onTertiaryContainer = Color(0xFF3D2800),
    background = Paper, onBackground = Ink, surface = Paper, onSurface = Ink,
    surfaceVariant = Color(0xFFEEEAF3), onSurfaceVariant = MutedInk, surfaceTint = Purple,
    inverseSurface = Ink, inverseOnSurface = Color(0xFFF8F6FA),
    error = OverRed, onError = Color.White, errorContainer = Color(0xFFFBE3E1), onErrorContainer = Color(0xFF5C1410),
    outline = Color(0xFF8D74B5), outlineVariant = Color(0xFFE3DFE8),
    surfaceBright = Paper, surfaceDim = Color(0xFFE3DFE8),
    surfaceContainerLowest = Color.White, surfaceContainerLow = Color(0xFFFAF8FC), surfaceContainer = Color(0xFFF8F6FA),
    surfaceContainerHigh = Color(0xFFF4F1F8), surfaceContainerHighest = Color(0xFFEEEAF3),
)

@OptIn(ExperimentalTextApi::class)
private val Figtree = FontFamily(
    listOf(400, 500, 600, 700, 800).map { w ->
        Font(R.font.figtree, FontWeight(w), variationSettings = FontVariation.Settings(FontVariation.weight(w)))
    },
)

internal val FigtreeTypography = Typography().run {
    // Material spaces letters for Roboto; Figtree is already wide enough.
    fun TextStyle.figtree() = copy(fontFamily = Figtree, letterSpacing = 0.sp)
    Typography(
        displayLarge = displayLarge.figtree(), displayMedium = displayMedium.figtree(), displaySmall = displaySmall.figtree(),
        headlineLarge = headlineLarge.figtree(),
        headlineMedium = headlineMedium.figtree().copy(fontSize = 36.sp, lineHeight = 40.sp, fontWeight = FontWeight.ExtraBold),
        headlineSmall = headlineSmall.figtree(),
        titleLarge = titleLarge.figtree().copy(fontSize = 20.sp, fontWeight = FontWeight.SemiBold),
        titleMedium = titleMedium.figtree().copy(fontSize = 17.sp, fontWeight = FontWeight.SemiBold),
        titleSmall = titleSmall.figtree(),
        bodyLarge = bodyLarge.figtree(), bodyMedium = bodyMedium.figtree(), bodySmall = bodySmall.figtree(),
        labelLarge = labelLarge.figtree(), labelMedium = labelMedium.figtree(), labelSmall = labelSmall.figtree(),
    )
}

/** Corners are the same in every theme. */
internal val AppShapes = Shapes(
    small = RoundedCornerShape(8.dp), medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp), extraLarge = RoundedCornerShape(24.dp),
)

/** Near-white, flat and divided by thin lines, with a deep purple accent. */
val LightTheme = AppTheme(
    colors = colors,
    typography = FigtreeTypography,
    shapes = AppShapes,
    style = AppStyle(
        background = Background(Paper),
        totals = TotalsStyle.Plain,
        rows = RowStyle.Divided,
        amount = AmountStyle.OUTLINED_PILL,
        rowAction = RowAction.TRASH,
        addButton = Fill(Purple),
        arrowButton = Color(0xFFEFEDF1),
        progressBar = Fill(Purple),
        progressTrack = Color(0xFFE8E0F3),
        folderHeader = SoftPurple,
        folderLine = Color(0xFFB79BE0),
        weight = WeightStyle(
            PastelSkies, ScaleStyle(Color(0xFFE8DEF8), Color(0xFFB9A8D8), Color(0xFFD6C8EF), Color(0xFF21182E)),
            row = Paper.copy(alpha = 0.78f), savedRow = Color(0xFFD7F0DE),
        ),
    ),
)
