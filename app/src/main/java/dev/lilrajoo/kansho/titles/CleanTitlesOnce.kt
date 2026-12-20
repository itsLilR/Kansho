package dev.lilrajoo.kansho.titles

import dev.lilrajoo.kansho.websource.TitleCleaner
import dev.lilrajoo.kansho.websource.WebsiteStore
import tachiyomi.core.common.preference.PreferenceStore
import tachiyomi.data.DatabaseHandler

// KANSHO -->
/** Cleans "- SiteName" / "Watch … Online Free" off titles saved from websites before the cleaner existed. Runs once. */
class CleanTitlesOnce(
    private val handler: DatabaseHandler,
    private val websites: WebsiteStore,
    private val store: PreferenceStore,
) {
    suspend fun run() {
        val done = store.getBoolean("kansho_titles_cleaned_v1", false)
        if (done.get()) return
        val names = websites.sites.value.associate { it.id to it.name }
        if (names.isNotEmpty()) {
            val rows = handler.awaitList { animesQueries.getAllAnime() }
            for (row in rows) {
                val site = names[row.source] ?: continue
                val cleaned = TitleCleaner.clean(row.title, site)
                if (cleaned != row.title) handler.await { titlesQueries.setTitle(cleaned, row._id) }
            }
        }
        done.set(true)
    }
}
// <-- KANSHO
