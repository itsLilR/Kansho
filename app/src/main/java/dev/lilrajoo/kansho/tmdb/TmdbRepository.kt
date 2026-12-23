package dev.lilrajoo.kansho.tmdb

import eu.kanade.tachiyomi.network.NetworkHelper
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.withPermit
import tachiyomi.core.common.preference.Preference
import tachiyomi.core.common.preference.PreferenceStore
import tachiyomi.data.DatabaseHandler
import tachiyomi.domain.manga.interactor.GetCustomMangaInfo
import tachiyomi.domain.manga.interactor.SetCustomMangaInfo
import tachiyomi.domain.manga.model.CustomMangaInfo
import tachiyomi.domain.manga.model.Manga

// KANSHO -->
class TmdbPreferences(private val store: PreferenceStore) {
    /** The user's own TMDB v3 API key or v4 read token. Empty means the feature is off. Saved encrypted. */
    fun apiKey(): Preference<String> =
        store.getObjectFromString(Preference.privateKey(LEGACY_KEY), "", KeyVault::seal, KeyVault::open)

    /** Last chosen Discover filters (type, genres, time windows), encoded by DiscoverFilters. Part of backups. */
    fun discoverFilters(): Preference<String> = store.getString("kansho_discover_filters", "")

    /** Replace the entry's own title, poster, description and genres with TMDB's once matched. */
    fun alwaysUse(): Preference<Boolean> = store.getBoolean("kansho_tmdb_always_use", true)

    /** Added sites list English titles only. Extensions aren't affected. */
    fun englishSitesOnly(): Preference<Boolean> = store.getBoolean("kansho_sites_english_only", true)

    companion object {
        /** Where versions up to 1.7.7-test5 saved the API key, which put it in every backup. */
        const val LEGACY_KEY = "kansho_tmdb_key"
    }
}

data class TmdbLink(val tmdbId: Long, val type: MediaType)

/** What the rest of the app can ask about a matched entry (categoriser, rating display). */
data class TmdbInfo(
    val mediaType: MediaType,
    /** ISO 3166-1 codes, e.g. "JP". */
    val originCountry: List<String>,
    val rating: Double?,
    val voteCount: Int,
    val year: Int?,
    val backdropUrl: String?,
    val cast: List<String>,
    /** True when the entry itself currently shows TMDB's title/poster/description/genres. */
    val applied: Boolean,
)

/** Links library entries to TMDB ids and caches responses for a week (details) in the app database. */
class TmdbRepository(
    private val handler: DatabaseHandler,
    private val getCustom: GetCustomMangaInfo,
    private val setCustom: SetCustomMangaInfo,
    private val network: NetworkHelper,
    private val prefs: TmdbPreferences,
) {
    val enabled: Boolean get() = prefs.apiKey().get().isNotBlank()

    val englishSitesOnly: Boolean get() = prefs.englishSitesOnly().get()

    private val cache = object : TmdbCache {
        override suspend fun get(key: String): String? {
            val row = handler.awaitOneOrNull { tmdbQueries.getCache(key) } ?: return null
            return row.body.takeIf { System.currentTimeMillis() - row.fetched_at < TTL_MS }
        }

        override suspend fun put(key: String, body: String) {
            handler.await { tmdbQueries.putCache(key, body, System.currentTimeMillis()) }
        }
    }

    /** Null when no key is set. */
    fun client(): TmdbClient? = prefs.apiKey().get().trim().takeIf { it.isNotEmpty() }
        ?.let { TmdbClient(network, it, cache) }

    suspend fun link(animeId: Long): TmdbLink? =
        handler.awaitOneOrNull { tmdbQueries.getLink(animeId) }?.let { row ->
            MediaType.entries.firstOrNull { it.path == row.media_type }?.let { TmdbLink(row.tmdb_id, it) }
        }

    suspend fun setLink(animeId: Long, hit: TmdbHit) {
        handler.await { tmdbQueries.upsertLink(animeId, hit.id, hit.type.path) }
        nextMemo.remove(animeId)
    }

    // ---- next episode ----

    private val netLimit = kotlinx.coroutines.sync.Semaphore(3)

    /**
     * The next unaired episode of a linked TV show, cached per show for about 12 hours (also when there is
     * none, so finished shows aren't asked again). Null with no key, no link, a movie, or when offline and
     * nothing is cached.
     */
    suspend fun nextEpisode(animeId: Long): NextEpisode? {
        nextMemo.peek(animeId)?.let { return it.value }
        return loadNextEpisode(animeId).also { nextMemo.put(animeId, it) }
    }

    /** Already known this session (library covers read it while composing, without waiting). */
    fun peekNextEpisode(animeId: Long): NextEpisodeMemo.Hit? = nextMemo.peek(animeId)

    private val nextMemo = NextEpisodeMemo()

    private suspend fun loadNextEpisode(animeId: Long): NextEpisode? {
        val link = link(animeId)?.takeIf { it.type == MediaType.Tv } ?: return null
        val key = "kansho_next/${link.tmdbId}"
        val row = handler.awaitOneOrNull { tmdbQueries.getCache(key) }
        val fresh = row != null && System.currentTimeMillis() - row.fetched_at < NEXT_TTL_MS
        if (!fresh) {
            val client = client()
            if (client != null) {
                val result = runCatching { netLimit.withPermit { client.nextEpisode(link.tmdbId) } }
                result.onSuccess { next ->
                    val body = next?.encode() ?: NextEpisode.NONE
                    handler.await { tmdbQueries.putCache(key, body, System.currentTimeMillis()) }
                    return next
                }
            }
        }
        // Fresh, or the refresh failed: use what we have.
        return row?.body?.let(NextEpisode::decode)
    }

    // ---- info API ----

    suspend fun info(animeId: Long): TmdbInfo? {
        val link = link(animeId) ?: return null
        val row = handler.awaitOneOrNull { tmdbQueries.getInfo(animeId) } ?: return null
        return row.toInfo(link.type)
    }

    /** Emits whenever the entry is matched, re-matched or unlinked. */
    fun infoFlow(animeId: Long): Flow<TmdbInfo?> =
        handler.subscribeToOneOrNull { tmdbQueries.getInfo(animeId) }.map { row ->
            val link = row?.let { link(animeId) }
            if (row == null || link == null) null else row.toInfo(link.type)
        }

    private fun tachiyomi.data.Tmdb_info.toInfo(type: MediaType) = TmdbInfo(
        mediaType = type,
        originCountry = origin_country.split(',').filter { it.isNotBlank() },
        rating = rating,
        voteCount = vote_count.toInt(),
        year = year?.toInt(),
        backdropUrl = backdrop_url,
        cast = cast_names.split(SEP).filter { it.isNotBlank() },
        applied = applied != 0L,
    )

    /**
     * Stores [d] for the entry. When "always use TMDB info" is on (and the entry is in the library, where
     * overrides apply) the entry's title, poster, description and genres are replaced; what was there
     * before is kept so [unlink] can put it back.
     */
    suspend fun saveMatch(manga: Manga, d: TmdbDetails) {
        val existing = handler.awaitOneOrNull { tmdbQueries.getInfo(manga.id) }
        val custom = getCustom.get(manga.id)
        val wasApplied = existing?.applied == 1L
        val apply = prefs.alwaysUse().get() && manga.favorite
        // Originals are whatever the entry showed before TMDB touched it.
        val prevTitle = if (wasApplied) existing?.prev_title else custom?.title
        val prevThumb = if (wasApplied) existing?.prev_thumbnail else custom?.thumbnailUrl
        val prevDesc = if (wasApplied) existing?.prev_description else custom?.description
        val prevGenre = if (wasApplied) existing?.prev_genre else custom?.genre?.joinToString(SEP.toString())
        val nowApplied = apply || wasApplied
        handler.await {
            tmdbQueries.upsertInfo(
                manga.id, TmdbImages.backdrop(d.backdropPath), d.year?.toLong(), d.rating, d.voteCount.toLong(),
                d.originCountry.joinToString(","), d.cast.joinToString(SEP.toString()) { it.name },
                if (nowApplied) 1L else 0L,
                if (nowApplied) prevTitle else null, if (nowApplied) prevThumb else null,
                if (nowApplied) prevDesc else null, if (nowApplied) prevGenre else null,
            )
        }
        if (nowApplied) {
            setCustom.set(
                CustomMangaInfo(
                    id = manga.id,
                    title = d.title.ifBlank { null },
                    author = custom?.author,
                    artist = custom?.artist,
                    thumbnailUrl = TmdbImages.poster(d.posterPath) ?: custom?.thumbnailUrl,
                    description = description(d) ?: custom?.description,
                    genre = d.genres.ifEmpty { null } ?: custom?.genre,
                    status = custom?.status,
                ),
            )
        }
    }

    /** Removes the match and puts back the info the entry had before TMDB replaced it. */
    suspend fun unlink(animeId: Long) {
        val existing = handler.awaitOneOrNull { tmdbQueries.getInfo(animeId) }
        if (existing?.applied == 1L) {
            val custom = getCustom.get(animeId)
            setCustom.set(
                CustomMangaInfo(
                    id = animeId,
                    title = existing.prev_title,
                    author = custom?.author,
                    artist = custom?.artist,
                    thumbnailUrl = existing.prev_thumbnail,
                    description = existing.prev_description,
                    genre = existing.prev_genre?.split(SEP)?.filter { it.isNotBlank() }?.ifEmpty { null },
                    status = custom?.status,
                ),
            )
        }
        handler.await {
            tmdbQueries.deleteInfo(animeId)
            tmdbQueries.deleteLink(animeId)
        }
        nextMemo.remove(animeId)
    }

    companion object {
        private const val SEP = '\u001F'
        private const val TTL_MS = 7L * 24 * 60 * 60 * 1000
        private const val NEXT_TTL_MS = 12L * 60 * 60 * 1000

        /** Overview plus the year and top cast, since entries have no fields of their own for those. */
        fun description(d: TmdbDetails): String? {
            val parts = buildList {
                d.overview?.let(::add)
                val facts = listOfNotNull(
                    d.year?.let { "Year: $it" },
                    d.cast.take(8).takeIf { it.isNotEmpty() }?.joinToString(", ", "Cast: ") { it.name },
                )
                if (facts.isNotEmpty()) add(facts.joinToString("\n"))
            }
            return parts.joinToString("\n\n").ifBlank { null }
        }
    }
}

// <-- KANSHO
