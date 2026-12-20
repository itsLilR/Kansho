package eu.kanade.tachiyomi.ui.browser

import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalContext
import androidx.core.net.toUri
import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import dev.lilrajoo.kansho.browser.BrowserContent
import dev.lilrajoo.kansho.browser.CapturedMedia
import dev.lilrajoo.kansho.browser.KanshoBrowser
import dev.lilrajoo.kansho.browser.KanshoBrowserHost
import eu.kanade.tachiyomi.ui.player.PlayerActivity

// KANSHO -->
/** The built-in browser (GeckoView + uBlock Origin), opened from the More tab. */
object KanshoBrowserScreen : Screen {
    private fun readResolve(): Any = KanshoBrowserScreen

    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val context = LocalContext.current
        LaunchedEffect(Unit) {
            KanshoBrowser.host = object : KanshoBrowserHost {
                // Plays in Kanshō's own mpv player with the page's Referer, User-Agent and cookies.
                override fun playMedia(media: CapturedMedia) {
                    context.startActivity(
                        PlayerActivity.newStandaloneIntent(
                            context,
                            media.url,
                            media.headers,
                            media.page.toUri().host.orEmpty(),
                        ),
                    )
                }

                // Secondary choice: whichever installed video player (mpv, VLC...) accepts it, with its headers.
                override fun playMediaExternal(media: CapturedMedia) {
                    val intent = Intent(Intent.ACTION_VIEW)
                        .setDataAndType(Uri.parse(media.url), "video/*")
                        .putExtra("headers", media.headers.flatMap { listOf(it.key, it.value) }.toTypedArray())
                        .putExtra("http-header-fields", media.headers.entries.joinToString(",") { "${it.key}: ${it.value}" })
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    context.startActivity(Intent.createChooser(intent, "Play").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }

                // M3 stub
                override fun saveToLibrary(url: String, title: String) = Unit
            }
        }
        BrowserContent(onExit = { navigator.pop() })
    }
}
// <-- KANSHO
