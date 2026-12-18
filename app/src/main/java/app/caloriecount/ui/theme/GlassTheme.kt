package app.caloriecount.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val Sky = Color(0xFFDFE0FE)
private val Ink = Color(0xFF1C1745)
private val MutedInk = Color(0xFF55517A)
private val Accent = Color(0xFF4F3FC6)
/** Glass at its clearest. */
private val Clear = Color.White.copy(alpha = 0.3f)
private val Selected = Color(0xFFD4D1FA)

private val colors = lightColorScheme(
    primary = Accent, onPrimary = Color(0xFFFFFFFF), primaryContainer = Selected, onPrimaryContainer = Ink,
    inversePrimary = Color(0xFFC3BEFA),
    secondary = MutedInk, onSecondary = Sky, secondaryContainer = Selected, onSecondaryContainer = Ink,
    tertiary = Color(0xFF8A5A00), onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFFFE9C2), onTertiaryContainer = Color(0xFF3D2800),
    background = Sky, onBackground = Ink, surface = Sky, onSurface = Ink,
    surfaceVariant = Color(0xFFE4E2FB), onSurfaceVariant = MutedInk, surfaceTint = Accent,
    inverseSurface = Color(0xFF1C1745), inverseOnSurface = Color(0xFFF4F3FF),
    error = Color(0xFFB3261E), onError = Color(0xFFFFFFFF), errorContainer = Color(0xFFFBE3E1), onErrorContainer = Color(0xFF5C1410),
    outline = Color(0xFF8680CC), outlineVariant = Color(0xFFBFC0E6),
    surfaceBright = Color(0xFFF4F3FF), surfaceDim = Color(0xFFE4E2FB),
    surfaceContainerLowest = Color(0xFFFFFFFF), surfaceContainerLow = Color(0xFFF4F3FF), surfaceContainer = Color(0xFFF1F0FF),
    surfaceContainerHigh = Color(0xFFF4F3FF), surfaceContainerHighest = Color(0xFFE4E2FB),
)

/** Blue to pink glows behind see-through panels. */
val GlassTheme = AppTheme(
    colors = colors, typography = FigtreeTypography, shapes = AppShapes,
    style = AppStyle(
        background = Background(
            Sky,
            listOf(
                Glow(Color(0xFFF3DCFB), 1f, 0.38f, 0.7f, 0.45f), Glow(Color(0xFFCFE3FF), 0f, 0.85f, 0.8f, 0.5f),
                Glow(Color(0xFFDADCFF), 0.15f, 0f, 0.6f, 0.35f), Glow(Color(0xFFECDCFF), 0.95f, 0.95f, 0.6f, 0.3f),
            ),
        ),
        totals = TotalsStyle.Card(
            fill = Fill(Clear), content = Ink, remaining = Accent,
            bar = Fill(listOf(Color(0xFF5D6CF0), Color(0xFF6A5FE8), Color(0xFF8656DD))), track = Color(0x80BEB2F5), over = Color(0xFFB3261E),
        ),
        rows = RowStyle.Cards(Clear), amount = AmountStyle.TONAL_BUTTONS, rowAction = RowAction.MENU,
        addButton = Fill(listOf(Color(0xFF5A63E6), Color(0xFF5B5EE0), Color(0xFF7A4FD0))), arrowButton = Color.White.copy(alpha = 0.65f),
        progressBar = Fill(Accent), progressTrack = Color(0x80BEB2F5),
        folderHeader = Color(0xB3D2CAFF), folderLine = Color(0xFF9D97EA),
        glass = Glass(
            edge = Color.White.copy(alpha = 0.82f), clear = Clear, corner = Color.White.copy(alpha = 0.66f),
            rim = Color.White.copy(alpha = 0.95f), shadow = Color(0x2E6052BE), folderTint = Color(0xFFD2CAFF), patch = Color(0x99C4B2FC),
        ),
        barShape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp),
        weight = WeightStyle(
            PastelSkies, ScaleStyle(Clear, Color.White, Color.White.copy(alpha = 0.55f), Color(0xFF2A2358)),
            row = Clear, savedRow = Color(0xFFD7F0DE),
        ),
    ),
)
