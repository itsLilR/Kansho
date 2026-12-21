package dev.lilrajoo.kansho.browser

import android.content.Context
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File

@Serializable
data class Bookmark(val url: String, val title: String)

@Serializable
data class HistoryEntry(val url: String, val title: String, val time: Long)

@Serializable
data class SiteSettings(val desktopMode: Boolean = false)

@Serializable
private data class StoreData(
    val bookmarks: List<Bookmark> = emptyList(),
    val history: List<HistoryEntry> = emptyList(),
    val sites: Map<String, SiteSettings> = emptyMap(),
    val popupAllowed: Set<String> = emptySet(),
    val desktopDefault: Boolean = false,
    val searchEngine: String = "duckduckgo",
    val closePrivateInBackground: Boolean = true,
    val lockPrivateTabs: Boolean = false,
    // KANSHO -->
    val openTabs: List<String> = emptyList(),
    val selectedTab: Int = 0,
    val learnWhileBrowsing: Boolean = true,
    val learnIgnored: Set<String> = emptySet(),
    // <-- KANSHO
)

/** Bookmarks, history and per-site settings, kept in one small JSON file. */
class BrowserStore(private val file: File) {
    constructor(context: Context) : this(File(context.filesDir, "kansho_browser.json"))

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    // KANSHO -->
    @Volatile
    private var data: StoreData = runCatching { json.decodeFromString<StoreData>(file.readText()) }
        .getOrDefault(StoreData())

    /** The ordinary tabs open when the app last changed them, restored after the app was killed. */
    val openTabs get() = data.openTabs
    val selectedTab get() = data.selectedTab
    fun saveTabs(urls: List<String>, selected: Int) {
        if (urls == data.openTabs && selected == data.selectedTab) return
        update { it.copy(openTabs = urls, selectedTab = selected) }
    }
    // <-- KANSHO

    val bookmarks get() = data.bookmarks
    val history get() = data.history
    val popupAllowed get() = data.popupAllowed

    // KANSHO -->
    val searchEngine get() = data.searchEngine
    val learnWhileBrowsing get() = data.learnWhileBrowsing
    val learnIgnored get() = data.learnIgnored
    fun setLearnWhileBrowsing(on: Boolean) = update { it.copy(learnWhileBrowsing = on) }
    fun ignoreLearning(host: String) = update { it.copy(learnIgnored = it.learnIgnored + host) }
    val desktopDefault get() = data.desktopDefault
    val closePrivateInBackground get() = data.closePrivateInBackground
    val lockPrivateTabs get() = data.lockPrivateTabs
    fun setLockPrivateTabs(on: Boolean) = update { it.copy(lockPrivateTabs = on) }
    fun setClosePrivateInBackground(on: Boolean) = update { it.copy(closePrivateInBackground = on) }
    fun setSearchEngine(id: String) = update { it.copy(searchEngine = id) }
    fun setDesktopDefault(on: Boolean) = update { it.copy(desktopDefault = on) }
    // <-- KANSHO

    @Synchronized
    private fun update(block: (StoreData) -> StoreData) {
        data = block(data)
        // KANSHO -->
        // Write beside the file, then rename, so being killed mid-write can't leave a half file that loses everything.
        runCatching {
            val tmp = File(file.parentFile, file.name + ".tmp")
            tmp.writeText(json.encodeToString(StoreData.serializer(), data))
            if (!tmp.renameTo(file)) {
                file.writeText(tmp.readText())
                tmp.delete()
            }
        }
        // <-- KANSHO
    }

    fun isBookmarked(url: String) = data.bookmarks.any { it.url == url }

    fun toggleBookmark(url: String, title: String) = update {
        if (isBookmarked(url)) {
            it.copy(bookmarks = it.bookmarks.filterNot { b -> b.url == url })
        } else {
            it.copy(bookmarks = it.bookmarks + Bookmark(url, title.ifBlank { url }))
        }
    }

    fun addHistory(url: String, title: String) = update {
        if (!url.startsWith("http")) return@update it
        val rest = it.history.filterNot { h -> h.url == url }
        it.copy(history = (listOf(HistoryEntry(url, title, System.currentTimeMillis())) + rest).take(1000))
    }

    fun clearHistory() = update { it.copy(history = emptyList()) }

    fun siteSettings(host: String): SiteSettings = data.sites[host] ?: SiteSettings(data.desktopDefault)

    fun setSiteSettings(host: String, settings: SiteSettings) = update { it.copy(sites = it.sites + (host to settings)) }

    fun setPopupAllowed(hosts: Set<String>) = update { it.copy(popupAllowed = hosts) }
}

// KANSHO -->
/** Search engines the address bar can use: id to (label, query URL prefix). */
val SEARCH_ENGINES = linkedMapOf(
    "duckduckgo" to ("DuckDuckGo" to "https://duckduckgo.com/?q="),
    "google" to ("Google" to "https://www.google.com/search?q="),
    "bing" to ("Bing" to "https://www.bing.com/search?q="),
)
// <-- KANSHO
