package app.caloriecount.ui.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.ui.graphics.Color
import app.caloriecount.domain.TimeOfDay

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

/** Each time of day in a deep version of its own color. */
private val DeepSkies: Map<TimeOfDay, SkyPalette> = mapOf(
    TimeOfDay.SUNRISE to SkyPalette(
        Color(0xFF4A3026), Color(0xFF2E1F24), Color(0xFF553629), Color(0xFF4A2F27), Color(0xFF3F2926),
        Color(0xFFB98A70), sun = SunriseSun, glow = Color(0x40FFE6B0),
    ),
    TimeOfDay.MIDDAY to SkyPalette(
        Color(0xFF4A3A1A), Color(0xFF2D2420), Color(0xFF57441F), Color(0xFF4C3B20), Color(0xFF403222),
        Color(0xFFB09A6A), sun = DaySun, glow = Color(0x40FFF8DE),
    ),
    TimeOfDay.AFTERNOON to SkyPalette(
        Color(0xFF2B3157), Color(0xFF1F2038), Color(0xFF343B66), Color(0xFF2D3359), Color(0xFF272B4A),
        Color(0xFF8188C0), sun = DaySun, glow = Color(0x40F2F3FF),
    ),
    TimeOfDay.SUNSET to SkyPalette(
        Color(0xFF4A2540), Color(0xFF2A1A33), Color(0xFF54304F), Color(0xFF452947), Color(0xFF37213E),
        Color(0xFFB98AA8), sun = SunsetSun, glow = Color(0x40FFE3DC),
    ),
    TimeOfDay.NIGHT to SkyPalette(
        Color(0xFF2B2150), Color(0xFF1A1430), Color(0xFF33285C), Color(0xFF2B2250), Color(0xFF241C42),
        Color(0xFF8F7BCB), sun = DaySun, glow = Color(0x40F4DEFD),
    ),
)

/** The dark version of [LightTheme]: very dark plum with a pale lavender accent. */
val DarkTheme = AppTheme(
    colors = colors, typography = FigtreeTypography, shapes = AppShapes,
    style = AppStyle(
        background = Background(Plum), totals = TotalsStyle.Plain, rows = RowStyle.Divided,
        amount = AmountStyle.OUTLINED_PILL, rowAction = RowAction.TRASH,
        addButton = Fill(Accent), arrowButton = Color(0xFF2A2435), progressBar = Fill(Accent), progressTrack = Color(0xFF352C47),
        folderHeader = Color(0xFF2B2140), folderLine = Color(0xFF7D62AB),
        weight = WeightStyle(
            DeepSkies, ScaleStyle(Color(0xFF3A3048), Color(0xFF5D4F74), Color(0xFF2C2438), Color(0xFF120D1A)),
            row = Plum.copy(alpha = 0.6f), savedRow = Color(0xFF1F4A30),
        ),
    ),
    isDark = true,
)
