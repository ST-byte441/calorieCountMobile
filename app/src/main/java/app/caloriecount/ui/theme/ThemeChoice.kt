package app.caloriecount.ui.theme

import app.caloriecount.settings.ThemeChoice

/** What the picker calls it. */
val ThemeChoice.label: String
    get() = when (this) {
        ThemeChoice.MATCH_PHONE -> "Match phone"
        ThemeChoice.LIGHT -> "Light"
        ThemeChoice.DARK -> "Dark"
        ThemeChoice.LAVENDER -> "Refined Lavender"
        ThemeChoice.WARM -> "Warm Editorial"
        ThemeChoice.GLASS -> "Airy Glass"
    }

fun ThemeChoice.theme(phoneIsDark: Boolean): AppTheme = when (this) {
    ThemeChoice.MATCH_PHONE -> if (phoneIsDark) DarkTheme else LightTheme
    ThemeChoice.LIGHT -> LightTheme
    ThemeChoice.DARK -> DarkTheme
    ThemeChoice.LAVENDER -> LavenderTheme
    ThemeChoice.WARM -> WarmTheme
    ThemeChoice.GLASS -> GlassTheme
}
