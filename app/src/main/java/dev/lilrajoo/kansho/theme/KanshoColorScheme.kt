package dev.lilrajoo.kansho.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import eu.kanade.presentation.theme.colorscheme.BaseColorScheme

/**
 * Kanshō: deep indigo (#1B1B3A) with a coral (#FF7A59) accent, matching the app icon.
 * Pure-black AMOLED comes from Anikku's existing "Pure black dark mode" switch.
 */
internal object KanshoColorScheme : BaseColorScheme() {

    override val darkScheme = darkColorScheme(
        primary = Color(0xFFFF7A59), onPrimary = Color(0xFF3A0B00),
        primaryContainer = Color(0xFF7A2A14), onPrimaryContainer = Color(0xFFFFDBD0),
        inversePrimary = Color(0xFFB0401F),
        secondary = Color(0xFFC3C1F0), onSecondary = Color(0xFF2A2A5A),
        secondaryContainer = Color(0xFF3A3A6E), onSecondaryContainer = Color(0xFFFFB5A0),
        tertiary = Color(0xFFFFB68A), onTertiary = Color(0xFF4A2000),
        tertiaryContainer = Color(0xFF6A3510), onTertiaryContainer = Color(0xFFFFDCC6),
        background = Color(0xFF1B1B3A), onBackground = Color(0xFFE6E4F5),
        surface = Color(0xFF1B1B3A), onSurface = Color(0xFFE6E4F5),
        surfaceVariant = Color(0xFF2E2E55), onSurfaceVariant = Color(0xFFC4C2DA),
        surfaceTint = Color(0xFFFF7A59),
        inverseSurface = Color(0xFFE6E4F5), inverseOnSurface = Color(0xFF2A2A48),
        outline = Color(0xFF8A88A6), outlineVariant = Color(0xFF3E3D63),
        surfaceBright = Color(0xFF3A3A60), surfaceDim = Color(0xFF1B1B3A),
        surfaceContainerLowest = Color(0xFF141430), surfaceContainerLow = Color(0xFF202042),
        surfaceContainer = Color(0xFF25254A), surfaceContainerHigh = Color(0xFF2E2E55),
        surfaceContainerHighest = Color(0xFF38385F),
    )

    override val lightScheme = lightColorScheme(
        primary = Color(0xFFB0401F), onPrimary = Color(0xFFFFFFFF),
        primaryContainer = Color(0xFFFFDBD0), onPrimaryContainer = Color(0xFF3A0B00),
        inversePrimary = Color(0xFFFF7A59),
        secondary = Color(0xFF4A4A85), onSecondary = Color(0xFFFFFFFF),
        secondaryContainer = Color(0xFFE2E0FF), onSecondaryContainer = Color(0xFF1B1B3A),
        tertiary = Color(0xFF8A4A1A), onTertiary = Color(0xFFFFFFFF),
        tertiaryContainer = Color(0xFFFFDCC6), onTertiaryContainer = Color(0xFF301400),
        background = Color(0xFFFCF8FF), onBackground = Color(0xFF1B1B3A),
        surface = Color(0xFFFCF8FF), onSurface = Color(0xFF1B1B3A),
        surfaceVariant = Color(0xFFE4E1F2), onSurfaceVariant = Color(0xFF46455E),
        surfaceTint = Color(0xFFB0401F),
        inverseSurface = Color(0xFF2E2E4A), inverseOnSurface = Color(0xFFF3EFFF),
        outline = Color(0xFF77768F), outlineVariant = Color(0xFFC8C5DA),
        surfaceBright = Color(0xFFFCF8FF), surfaceDim = Color(0xFFDCD8E8),
        surfaceContainerLowest = Color(0xFFFFFFFF), surfaceContainerLow = Color(0xFFF6F2FC),
        surfaceContainer = Color(0xFFF0ECF7), surfaceContainerHigh = Color(0xFFEAE6F2),
        surfaceContainerHighest = Color(0xFFE4E1EC),
    )
}
