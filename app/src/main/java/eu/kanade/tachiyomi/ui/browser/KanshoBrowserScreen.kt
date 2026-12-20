package eu.kanade.tachiyomi.ui.browser

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalContext
import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import dev.lilrajoo.kansho.browser.BrowserContent

// KANSHO -->
/** The built-in browser (GeckoView + uBlock Origin), opened from the More tab. */
object KanshoBrowserScreen : Screen {
    private fun readResolve(): Any = KanshoBrowserScreen

    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val context = LocalContext.current
        LaunchedEffect(Unit) { installKanshoBrowserHost(context) }
        BrowserContent(onExit = { navigator.pop() })
        SaveToLibraryDialog()
    }
}
// <-- KANSHO
