package eu.kanade.tachiyomi.ui.more

// KANSHO -->
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import eu.kanade.presentation.components.AppBar
import eu.kanade.presentation.manga.components.MarkdownRender
import eu.kanade.presentation.util.Screen
import eu.kanade.tachiyomi.network.GET
import eu.kanade.tachiyomi.network.NetworkHelper
import eu.kanade.tachiyomi.network.awaitSuccess
import eu.kanade.tachiyomi.util.system.openInBrowser
import org.intellij.markdown.flavours.gfm.GFMFlavourDescriptor
import tachiyomi.core.common.util.lang.withIOContext
import tachiyomi.i18n.kmk.KMR
import tachiyomi.presentation.core.components.material.Scaffold
import tachiyomi.presentation.core.components.material.padding
import tachiyomi.presentation.core.i18n.stringResource
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

/**
 * "What's coming (soon)": the not-yet-done items of the README roadmap, top priority first.
 */
class KanshoRoadmapScreen : Screen() {

    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val context = LocalContext.current
        var text by remember { mutableStateOf<String?>(null) }

        LaunchedEffect(Unit) {
            text = runCatching { withIOContext { fetchRoadmap() } }
                .getOrElse { "Couldn't load the roadmap. Check your connection." }
        }

        Scaffold(
            topBar = {
                AppBar(
                    title = stringResource(KMR.strings.whats_coming),
                    navigateUp = navigator::pop,
                    scrollBehavior = it,
                )
            },
        ) { contentPadding ->
            val current = text
            if (current == null) {
                // centered loading indicator
                androidx.compose.foundation.layout.Box(
                    modifier = Modifier.padding(contentPadding).fillMaxSize(),
                    contentAlignment = androidx.compose.ui.Alignment.Center,
                ) { CircularProgressIndicator() }
                return@Scaffold
            }
            Column(
                modifier = Modifier
                    .padding(contentPadding)
                    .verticalScroll(rememberScrollState())
                    .padding(MaterialTheme.padding.medium)
                    .fillMaxWidth(),
            ) {
                MarkdownRender(content = current, flavour = GFMFlavourDescriptor())
                TextButton(onClick = { context.openInBrowser(README_PAGE) }) {
                    Text("Open on GitHub")
                }
            }
        }
    }

    private suspend fun fetchRoadmap(): String {
        val readme = Injekt.get<NetworkHelper>().client
            .newCall(GET(README_RAW))
            .awaitSuccess()
            .use { it.body.string() }
        return parseRoadmap(readme)
    }

    companion object {
        private const val BRANCH = "kansho"
        private const val README_RAW = "https://raw.githubusercontent.com/lilrajoo/Kansho/$BRANCH/README.md"
        private const val README_PAGE = "https://github.com/lilrajoo/Kansho/blob/$BRANCH/README.md#%EF%B8%8F-roadmap"

        /** Unchecked `- [ ]` items of the README "Roadmap" section, in README (priority) order. */
        fun parseRoadmap(readme: String): String {
            val section = readme.lines()
                .dropWhile { !(it.startsWith("## ") && it.contains("Roadmap", ignoreCase = true)) }
                .drop(1)
                .takeWhile { !it.startsWith("## ") }
            val upcoming = section
                .filter { it.trimStart().startsWith("- [ ]") }
                .mapIndexed { i, line -> "${i + 1}. " + line.trimStart().removePrefix("- [ ]").trim() }
            return if (upcoming.isEmpty()) "Everything on the roadmap is done." else upcoming.joinToString("\n")
        }
    }
}
// <-- KANSHO
