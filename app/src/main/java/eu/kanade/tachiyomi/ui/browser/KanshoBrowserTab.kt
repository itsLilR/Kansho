package eu.kanade.tachiyomi.ui.browser

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.outlined.Language
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.LocalContext
import cafe.adriel.voyager.navigator.tab.LocalTabNavigator
import cafe.adriel.voyager.navigator.tab.TabOptions
import dev.lilrajoo.kansho.browser.BrowserContent
import dev.lilrajoo.kansho.browser.BrowserHolder
import dev.lilrajoo.kansho.i18n.KSR
import eu.kanade.domain.ui.UiPreferences
import eu.kanade.presentation.util.Tab
import tachiyomi.presentation.core.i18n.stringResource
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

// KANSHO -->
/** The Browser tab in the bottom bar. Its open pages survive switching tabs ([BrowserHolder]). */
data object KanshoBrowserTab : Tab {
    @Suppress("unused")
    private fun readResolve(): Any = KanshoBrowserTab

    override val options: TabOptions
        @Composable
        get() {
            val isSelected = LocalTabNavigator.current.current.key == key
            return TabOptions(
                index = 6u,
                title = stringResource(KSR.strings.label_browser),
                icon = rememberVectorPainter(if (isSelected) Icons.Filled.Language else Icons.Outlined.Language),
            )
        }

    @Composable
    override fun Content() {
        val context = LocalContext.current
        val tabNavigator = LocalTabNavigator.current
        LaunchedEffect(Unit) { installKanshoBrowserHost(context) }
        val request = BrowserHolder.openRequest
        BrowserContent(
            // Back out of the last page: return to the start tab.
            onExit = { tabNavigator.current = Injekt.get<UiPreferences>().startScreen().get().tab },
            startUrl = request?.second,
            persistent = true,
            openKey = request?.first ?: 0L,
        )
        SaveToLibraryDialog()
    }
}
// <-- KANSHO
