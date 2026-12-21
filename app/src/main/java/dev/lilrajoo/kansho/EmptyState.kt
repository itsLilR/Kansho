package dev.lilrajoo.kansho

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import tachiyomi.presentation.core.screens.EmptyScreen

// KANSHO -->
/** Icon and one line, centred. Same look as [EmptyScreen], which every screen uses. */
@Composable
fun KanshoEmptyState(icon: ImageVector, message: String, modifier: Modifier = Modifier) {
    EmptyScreen(message = message, modifier = modifier, icon = icon)
}
// <-- KANSHO
