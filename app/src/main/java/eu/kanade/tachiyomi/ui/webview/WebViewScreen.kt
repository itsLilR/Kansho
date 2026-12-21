package eu.kanade.tachiyomi.ui.webview

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import cafe.adriel.voyager.core.model.rememberScreenModel
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import eu.kanade.presentation.util.AssistContentScreen
import eu.kanade.presentation.util.Screen
import eu.kanade.presentation.webview.WebViewScreenContent
import eu.kanade.tachiyomi.data.connections.discord.DiscordRPCService
import eu.kanade.tachiyomi.data.connections.discord.DiscordScreen
import uy.kohesive.injekt.api.get

class WebViewScreen(
    private val url: String,
    private val initialTitle: String? = null,
    private val sourceId: Long? = null,
) : Screen(), AssistContentScreen {

    private var assistUrl: String? = null

    override fun onProvideAssistUrl() = assistUrl

    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val context = LocalContext.current
        val screenModel = rememberScreenModel { WebViewScreenModel(sourceId) }

        // KANSHO -->
        // Added sites (and pages with no source) open in the Browser tab: tabs, ad blocking, auto-learn.
        // Extensions keep this screen: it sends their headers and user agent, which their Cloudflare check is tied to.
        val inBrowserTab = remember {
            val id = sourceId ?: return@remember true
            val manager: tachiyomi.domain.source.service.SourceManager = uy.kohesive.injekt.Injekt.get()
            (manager.get(id) as? eu.kanade.tachiyomi.animesource.AnimeCatalogueSource)?.lang == dev.lilrajoo.kansho.websource.WebSource.WEBSITE_LANG
        }
        if (inBrowserTab) {
            LaunchedEffect(Unit) {
                dev.lilrajoo.kansho.browser.BrowserHolder.open(url)
                navigator.popUntilRoot()
                eu.kanade.tachiyomi.ui.home.HomeScreen.openTab(eu.kanade.tachiyomi.ui.home.HomeScreen.Tab.Browser)
            }
            return
        }
        // <-- KANSHO

        WebViewScreenContent(
            onNavigateUp = { navigator.pop() },
            initialTitle = initialTitle,
            url = url,
            headers = screenModel.headers,
            defaultUserAgentProvider = screenModel::defaultUserAgentProvider,
            onUrlChange = { assistUrl = it },
            onShare = { screenModel.shareWebpage(context, it) },
            onOpenInBrowser = { screenModel.openInBrowser(context, it) },
            onClearCookies = screenModel::clearCookies,
        )

        // KMK -->
        LaunchedEffect(Unit) {
            with(DiscordRPCService) {
                // ANK -->
                requestScreen(context, DiscordScreen.WEBVIEW)
                // ANK <--
            }
        }
        // <-- KMK
    }
}
