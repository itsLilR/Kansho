package dev.lilrajoo.kansho.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import eu.kanade.presentation.theme.colorscheme.BaseColorScheme

/**
 * The Routines app's own scheme (light "Sunset", dark "Midnight"), copied from Routines' Colours.kt.
 * Routines' other themes (Green Apple, Lavender, Nord, Strawberry, Tidal Wave, Monochrome) already exist
 * in Anikku under the same names, and its AMOLED mode is Anikku's "Pure black dark mode".
 */
internal object RoutinesColorScheme : BaseColorScheme() {

    override val darkScheme = darkColorScheme(
        primary = Color(0xFF9FB6E6), onPrimary = Color(0xFF0F2550),
        primaryContainer = Color(0xFF2B4274), onPrimaryContainer = Color(0xFFD9E3FF),
        inversePrimary = Color(0xFF3A5CA8),
        secondary = Color(0xFFB9B9E8), onSecondary = Color(0xFF262663),
        secondaryContainer = Color(0xFF3B3C75), onSecondaryContainer = Color(0xFFE2E1FF),
        tertiary = Color(0xFF9CCBDD), onTertiary = Color(0xFF053543),
        tertiaryContainer = Color(0xFF1F4A5C), onTertiaryContainer = Color(0xFFC3E8F7),
        background = Color(0xFF0C101C), onBackground = Color(0xFFE1E4F0),
        surface = Color(0xFF0C101C), onSurface = Color(0xFFE1E4F0),
        surfaceVariant = Color(0xFF262D42), onSurfaceVariant = Color(0xFFB7BDD2),
        surfaceTint = Color(0xFF9FB6E6),
        inverseSurface = Color(0xFFE1E4F0), inverseOnSurface = Color(0xFF2A3042),
        outline = Color(0xFF8187A0), outlineVariant = Color(0xFF3A4259),
        surfaceBright = Color(0xFF2A3248), surfaceDim = Color(0xFF0C101C),
        surfaceContainerLowest = Color(0xFF070A14), surfaceContainerLow = Color(0xFF111627),
        surfaceContainer = Color(0xFF151B2D), surfaceContainerHigh = Color(0xFF1D2438),
        surfaceContainerHighest = Color(0xFF272F45),
    )

    override val lightScheme = lightColorScheme(
        primary = Color(0xFFB3410A), onPrimary = Color(0xFFFFFFFF),
        primaryContainer = Color(0xFFFFDBCB), onPrimaryContainer = Color(0xFF380D00),
        inversePrimary = Color(0xFFFFB59A),
        secondary = Color(0xFF8A5100), onSecondary = Color(0xFFFFFFFF),
        secondaryContainer = Color(0xFFFFE1B8), onSecondaryContainer = Color(0xFF2B1700),
        tertiary = Color(0xFFA8325A), onTertiary = Color(0xFFFFFFFF),
        tertiaryContainer = Color(0xFFFFD9E0), onTertiaryContainer = Color(0xFF3F0016),
        background = Color(0xFFFFF8F5), onBackground = Color(0xFF201A17),
        surface = Color(0xFFFFF8F5), onSurface = Color(0xFF201A17),
        surfaceVariant = Color(0xFFF5DED4), onSurfaceVariant = Color(0xFF52443C),
        surfaceTint = Color(0xFFB3410A),
        inverseSurface = Color(0xFF362F2B), inverseOnSurface = Color(0xFFFBEEE8),
        outline = Color(0xFF85736A), outlineVariant = Color(0xFFD8C2B8),
        surfaceBright = Color(0xFFFFF8F5), surfaceDim = Color(0xFFE8D6CE),
        surfaceContainerLowest = Color(0xFFFFFFFF), surfaceContainerLow = Color(0xFFFFF1EB),
        surfaceContainer = Color(0xFFF8EBE5), surfaceContainerHigh = Color(0xFFF3E3DC),
        surfaceContainerHighest = Color(0xFFEDDDD6),
    )
}
