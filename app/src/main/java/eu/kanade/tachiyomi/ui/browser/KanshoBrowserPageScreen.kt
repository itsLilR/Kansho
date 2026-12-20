package eu.kanade.tachiyomi.ui.browser

import androidx.compose.runtime.Composable
import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import dev.lilrajoo.kansho.browser.BrowserContent

// KANSHO -->
/** The built-in browser opened on one page, e.g. when website detection fails or a bot check needs the user. */
data class KanshoBrowserPageScreen(val url: String) : Screen {
    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        BrowserContent(onExit = { navigator.pop() }, startUrl = url)
    }
}
// <-- KANSHO
