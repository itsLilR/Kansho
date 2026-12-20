package eu.kanade.tachiyomi.ui.browser

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalContext
import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import dev.lilrajoo.kansho.browser.BrowserContent

// KANSHO -->
/**
 * The built-in browser opened on one page, e.g. when website detection fails or a bot check needs the user.
 * With [teach] it starts in teach mode: the user taps a show, an episode and the video once.
 */
data class KanshoBrowserPageScreen(val url: String, val teach: Boolean = false) : Screen {
    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val context = LocalContext.current
        LaunchedEffect(Unit) { installKanshoBrowserHost(context) }
        BrowserContent(onExit = { navigator.pop() }, startUrl = url, teach = teach)
        SaveToLibraryDialog()
    }
}
// <-- KANSHO
