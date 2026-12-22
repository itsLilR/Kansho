package dev.lilrajoo.kansho.websource

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.security.MessageDigest

// KANSHO -->
@Serializable
data class SavedTitle(val url: String, val title: String, val thumbnail: String?)

/** One page of a site's list, with what is needed to load the page after it. */
@Serializable
data class SavedList(
    val at: Long,
    val titles: List<SavedTitle>,
    val hasNext: Boolean,
    /** Address of the page after this one. */
    val next: String? = null,
    /** For lists that grow while scrolling: how many titles had been given out. */
    val given: Int? = null,
)

/** Remembers the lists of the user's websites, also after a restart, so opening a site again doesn't wait for it. */
class ListCache(private val dir: File?, private val now: () -> Long = System::currentTimeMillis) {
    private val json = Json { ignoreUnknownKeys = true }
    private val memory = object : LinkedHashMap<String, SavedList>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: Map.Entry<String, SavedList>) = size > MEMORY
    }
    private var cleaned = false

    @Synchronized
    fun get(key: String): SavedList? {
        val hit = memory[key] ?: read(key)?.also { memory[key] = it } ?: return null
        return hit.takeIf { age(it) in 0..KEEP_MS }
    }

    @Synchronized
    fun put(key: String, titles: List<SavedTitle>, hasNext: Boolean, next: String?, given: Int?) {
        val list = SavedList(now(), titles, hasNext, next, given)
        memory[key] = list
        val dir = dir ?: return
        // The cache is a convenience: a full disk must not break browsing.
        runCatching {
            dir.mkdirs()
            if (!cleaned) clean(dir)
            file(dir, key).writeText(json.encodeToString(list))
        }
    }

    fun age(list: SavedList) = now() - list.at

    private fun read(key: String): SavedList? =
        dir?.let { d -> runCatching { json.decodeFromString<SavedList>(file(d, key).readText()) }.getOrNull() }

    private fun clean(dir: File) {
        cleaned = true
        dir.listFiles()?.filter { now() - it.lastModified() > KEEP_MS }?.forEach { it.delete() }
    }

    private fun file(dir: File, key: String) = File(
        dir,
        MessageDigest.getInstance("SHA-256").digest(key.toByteArray()).joinToString("") { "%02x".format(it) } + ".json",
    )

    companion object {
        const val KEEP_MS = 24 * 60 * 60 * 1000L
        private const val MEMORY = 60
    }
}
// <-- KANSHO
