package dev.lilrajoo.kansho.websource

import android.content.Context
import eu.kanade.tachiyomi.network.NetworkHelper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.Request

// KANSHO -->
/** The user's saved websites, kept as JSON in SharedPreferences. No database schema involved. */
class WebsiteStore(context: Context) {
    private val prefs = context.getSharedPreferences("kansho_websites", Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true }
    private val _sites = MutableStateFlow(load())
    val sites: StateFlow<List<SiteConfig>> = _sites.asStateFlow()

    private fun load(): List<SiteConfig> =
        prefs.getString(KEY, null)?.let { runCatching { json.decodeFromString<List<SiteConfig>>(it) }.getOrNull() }.orEmpty()

    @Synchronized
    fun save(config: SiteConfig) {
        write(_sites.value.filterNot { it.id == config.id } + config)
    }

    @Synchronized
    fun remove(id: Long) = write(_sites.value.filterNot { it.id == id })

    /** One JSON text per site, for backups. */
    fun export(): List<String> = _sites.value.map { json.encodeToString(it) }

    /** Adds the sites of a backup; one that is already here takes the backup's settings. Unreadable ones are left out. */
    @Synchronized
    fun restore(backup: List<String>) {
        val restored = backup.mapNotNull { runCatching { json.decodeFromString<SiteConfig>(it) }.getOrNull() }.associateBy { it.id }
        if (restored.isEmpty()) return
        val here = _sites.value
        write(here.map { restored[it.id] ?: it } + restored.values.filter { r -> here.none { it.id == r.id } })
    }

    private fun write(list: List<SiteConfig>) {
        prefs.edit().putString(KEY, json.encodeToString(list)).apply()
        _sites.value = list
    }

    private companion object {
        const val KEY = "sites"
    }
}

/** Detection over the app's own client: same cookies, so a Cloudflare check the user passed is reused. */
suspend fun detectWebsite(network: NetworkHelper, url: String, renderer: PageRenderer? = null): DetectionOutcome {
    val fetcher = PageFetcher { target ->
        val req = Request.Builder().url(target).header("User-Agent", network.defaultUserAgentProvider()).build()
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            network.client.newCall(req).execute().use { FetchResult(it.code, it.body.string(), it.request.url.toString()) }
        }
    }
    return SiteDetector(fetcher, renderer = renderer).detect(url)
}
// <-- KANSHO
