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
import eu.kanade.presentation.util.Screen
import eu.kanade.tachiyomi.network.GET
import eu.kanade.tachiyomi.network.NetworkHelper
import eu.kanade.tachiyomi.network.awaitSuccess
import eu.kanade.tachiyomi.util.system.openInBrowser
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
        var sections by remember { mutableStateOf<List<RoadmapSection>?>(null) }
        var error by remember { mutableStateOf(false) }

        LaunchedEffect(Unit) {
            runCatching { withIOContext { fetchRoadmap() } }
                .onSuccess { sections = it }
                .onFailure {
                    error = true
                    sections = emptyList()
                }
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
            val current = sections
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
                if (error) {
                    Text("Couldn't load the roadmap. Check your connection.")
                } else if (current.isEmpty()) {
                    Text("Everything on the roadmap is done.")
                }
                current.forEach { section ->
                    Text(
                        section.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(top = MaterialTheme.padding.medium, bottom = MaterialTheme.padding.small),
                    )
                    section.items.forEach { item ->
                        Text("\u2022  $item", modifier = Modifier.padding(bottom = MaterialTheme.padding.extraSmall))
                    }
                }
                TextButton(onClick = { context.openInBrowser(README_PAGE) }) {
                    Text("Open on GitHub")
                }
            }
        }
    }

    private suspend fun fetchRoadmap(): List<RoadmapSection> {
        // Never stale: skip OkHttp and GitHub CDN caches (query changes every call, headers say no-cache).
        val request = okhttp3.Request.Builder()
            .url("$README_RAW?nocache=${System.currentTimeMillis()}")
            .header("Cache-Control", "no-cache")
            .header("Pragma", "no-cache")
            .cacheControl(okhttp3.CacheControl.FORCE_NETWORK)
            .build()
        val readme = Injekt.get<NetworkHelper>().client
            .newCall(request)
            .awaitSuccess()
            .use { it.body.string() }
        return parseRoadmap(readme)
    }

    companion object {
        private const val BRANCH = "kansho"
        private const val README_RAW = "https://raw.githubusercontent.com/lilrajoo/Kansho/$BRANCH/README.md"
        private const val README_PAGE = "https://github.com/lilrajoo/Kansho/blob/$BRANCH/README.md#%EF%B8%8F-roadmap"

        /** Unchecked `- [ ]` items of the README "Roadmap" section grouped under their `###` headings. */
        fun parseRoadmap(readme: String): List<RoadmapSection> {
            val section = readme.lines()
                .dropWhile { !(it.startsWith("## ") && it.contains("Roadmap", ignoreCase = true)) }
                .drop(1)
                .takeWhile { !it.startsWith("## ") }
            val result = ArrayList<RoadmapSection>()
            var title = "More"
            var items = ArrayList<String>()
            fun flush() {
                if (items.isNotEmpty()) result += RoadmapSection(title, items)
                items = ArrayList()
            }
            for (line in section) {
                val t = line.trim()
                when {
                    t.startsWith("### ") -> {
                        flush()
                        title = t.removePrefix("### ").trim()
                    }
                    t.startsWith("- [ ]") -> items += t.removePrefix("- [ ]").trim().replace("**", "")
                }
            }
            flush()
            return result
        }
    }
}

data class RoadmapSection(val title: String, val items: List<String>)
// <-- KANSHO
