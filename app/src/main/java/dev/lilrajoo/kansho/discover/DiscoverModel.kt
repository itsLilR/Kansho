package dev.lilrajoo.kansho.discover

import cafe.adriel.voyager.core.model.StateScreenModel
import cafe.adriel.voyager.core.model.screenModelScope
import dev.lilrajoo.kansho.tmdb.DiscoverFilters
import dev.lilrajoo.kansho.tmdb.DiscoverPlans
import dev.lilrajoo.kansho.tmdb.DiscoverRow
import dev.lilrajoo.kansho.tmdb.DiscoverSort
import dev.lilrajoo.kansho.tmdb.FilterType
import dev.lilrajoo.kansho.tmdb.GenreLists
import dev.lilrajoo.kansho.tmdb.LibraryEntryInfo
import dev.lilrajoo.kansho.tmdb.LibraryIndex
import dev.lilrajoo.kansho.tmdb.MediaType
import dev.lilrajoo.kansho.tmdb.PlanItem
import dev.lilrajoo.kansho.tmdb.TitleKey
import dev.lilrajoo.kansho.tmdb.TmdbClient
import dev.lilrajoo.kansho.tmdb.TmdbDetails
import dev.lilrajoo.kansho.tmdb.TmdbHit
import dev.lilrajoo.kansho.tmdb.TmdbRepository
import dev.lilrajoo.kansho.websource.WebSource
import eu.kanade.domain.source.service.SourcePreferences
import eu.kanade.tachiyomi.source.CatalogueSource
import eu.kanade.tachiyomi.source.getSearchManga
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import logcat.LogPriority
import mihon.domain.manga.model.toDomainManga
import tachiyomi.core.common.util.QuerySanitizer.sanitize
import tachiyomi.core.common.util.system.logcat
import tachiyomi.domain.manga.interactor.GetLibraryManga
import tachiyomi.domain.manga.interactor.NetworkToLocalManga
import tachiyomi.domain.source.service.SourceManager
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import java.time.LocalDate

// KANSHO -->
/** One place a title was found. [mangaId] is set for source results (tap opens it), [hit] for TMDB ones. */
data class FoundItem(
    val title: String,
    val year: Int?,
    val thumbnail: String?,
    val inLibrary: Boolean,
    val mangaId: Long? = null,
    val hit: TmdbHit? = null,
    val alsoIn: List<String> = emptyList(),
    val sourceName: String? = null,
)

enum class Origin { Tmdb, Sources, Websites }

data class Section(val origin: Origin, val items: List<FoundItem> = emptyList(), val loading: Boolean = true)

sealed interface RowState {
    data object Loading : RowState
    data class Loaded(val hits: List<TmdbHit>) : RowState
    data object Failed : RowState
}

data class DiscoverState(
    val hasKey: Boolean = true,
    val filters: DiscoverFilters = DiscoverFilters(),
    val genres: GenreLists = GenreLists(),
    val genresLoading: Boolean = false,
    val rows: Map<DiscoverRow, RowState> = emptyMap(),
    val query: String = "",
    val sections: List<Section> = emptyList(),
    val detail: TmdbHit? = null,
    val detailInfo: TmdbDetails? = null,
    val library: LibraryIndex = LibraryIndex.EMPTY,
) {
    val searching: Boolean get() = query.isNotBlank()
}

@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
class DiscoverModel(
    private val tmdb: TmdbRepository = Injekt.get(),
    private val sourceManager: SourceManager = Injekt.get(),
    private val sourcePreferences: SourcePreferences = Injekt.get(),
    private val getLibrary: GetLibraryManga = Injekt.get(),
    private val networkToLocal: NetworkToLocalManga = Injekt.get(),
    private val network: eu.kanade.tachiyomi.network.NetworkHelper = Injekt.get(),
    private val handler: tachiyomi.data.DatabaseHandler = Injekt.get(),
    private val tmdbPrefs: dev.lilrajoo.kansho.tmdb.TmdbPreferences = Injekt.get(),
) : StateScreenModel<DiscoverState>(DiscoverState()) {

    private val queryFlow = MutableStateFlow("")

    // Above init: with a saved genre the rows that load there need it right away.
    private val genreLock = kotlinx.coroutines.sync.Mutex()

    init {
        mutableState.update { it.copy(filters = DiscoverFilters.decode(tmdbPrefs.discoverFilters().get())) }
        loadRows()
        screenModelScope.launch(Dispatchers.IO) {
            val index = runCatching { libraryIndex() }.getOrDefault(LibraryIndex.EMPTY)
            mutableState.update { it.copy(library = index) }
        }
        screenModelScope.launch(Dispatchers.IO) {
            queryFlow.debounce(400).distinctUntilChanged().collectLatest { search(it.trim()) }
        }
    }

    /** No cache in the client: rows are cached here for an hour instead of the repository's week. */
    private fun client(): TmdbClient? =
        tmdbPrefs.apiKey().get().trim().takeIf { it.isNotEmpty() }?.let { TmdbClient(network, it) }

    fun refreshKey() {
        val has = client() != null
        if (has != state.value.hasKey || (has && state.value.rows.isEmpty())) {
            mutableState.update { it.copy(hasKey = has) }
            loadRows()
        }
    }

    fun setKind(type: FilterType) = setFilters { it.copy(type = type) }

    fun toggleGenre(name: String) = setFilters {
        it.copy(genres = if (name in it.genres) it.genres - name else it.genres + name)
    }

    fun setSort(sort: DiscoverSort) = setFilters { it.copy(sort = sort) }

    fun resetFilters() = setFilters { DiscoverFilters() }

    private fun setFilters(change: (DiscoverFilters) -> DiscoverFilters) {
        val next = change(state.value.filters)
        if (next == state.value.filters) return
        tmdbPrefs.discoverFilters().set(next.encode())
        mutableState.update { it.copy(filters = next, rows = emptyMap()) }
        loadRows()
    }

    /** Called when the genre picker opens: the lists have to be there before anything can be picked. */
    fun loadGenres() {
        screenModelScope.launch(Dispatchers.IO) { ensureGenres() }
    }

    /** TV and movie genre lists, once; the client's cache keeps them for a week. */
    private suspend fun ensureGenres() = genreLock.withLock {
        if (state.value.genres.names().isNotEmpty()) return@withLock
        val client = tmdb.client() ?: return@withLock
        mutableState.update { it.copy(genresLoading = true) }
        val lists = try {
            GenreLists(client.genres(MediaType.Tv), client.genres(MediaType.Movie))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logcat(LogPriority.WARN, e) { "Couldn't load the genre lists" }
            null
        }
        mutableState.update { it.copy(genres = lists ?: it.genres, genresLoading = false) }
    }

    private fun loadRows() {
        val client = client()
        mutableState.update { it.copy(hasKey = client != null) }
        if (client == null) return
        val filters = state.value.filters
        val today = LocalDate.now()
        DiscoverPlans.rows(filters).forEach { row ->
            mutableState.update { it.copy(rows = it.rows + (row to RowState.Loading)) }
            screenModelScope.launch(Dispatchers.IO) {
                if (filters.genres.isNotEmpty()) ensureGenres()
                val plan = DiscoverPlans.plan(row, filters, state.value.genres, today)
                val result = try {
                    RowState.Loaded(mergePlan(plan.map { fetchItem(client, it) }, DiscoverPlans.mixByPopularity(row, filters)))
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    RowState.Failed
                }
                // Ignore a late answer for filters the user already changed.
                mutableState.update { if (it.filters == filters) it.copy(rows = it.rows + (row to result)) else it }
            }
        }
    }

    /** Pages are cached for an hour. Client-side filtering reads up to a few pages so the row isn't nearly empty. */
    private suspend fun fetchItem(client: TmdbClient, item: PlanItem): List<TmdbHit> {
        val maxPages = if (item.needsClientFilter) MAX_FILTER_PAGES else 1
        val out = ArrayList<TmdbHit>()
        for (page in 1..maxPages) {
            val key = item.request.path + item.request.params.toSortedMap() + "#$page"
            val raw = DiscoverCache.get(key) ?: try {
                client.discover(item.request, page).also { DiscoverCache.put(key, it) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (page == 1) throw e else break
            }
            if (raw.isEmpty()) break
            out += raw.filter(item::accepts)
            if (out.size >= ROW_TARGET) break
        }
        return out
    }

    /**
     * One list stays as TMDB ordered it. Two (TV + movies) are mixed by popularity, or alternated when the row is
     * ordered by something else, so each keeps its own order.
     */
    private fun mergePlan(lists: List<List<TmdbHit>>, byPopularity: Boolean): List<TmdbHit> = when {
        lists.size == 1 -> lists[0]
        byPopularity -> lists.flatten().sortedByDescending { it.popularity }
        else -> (0 until (lists.maxOfOrNull { it.size } ?: 0)).flatMap { i -> lists.mapNotNull { it.getOrNull(i) } }
    }.distinctBy { it.type to it.id }

    fun retry() = loadRows()

    fun setQuery(query: String) {
        mutableState.update { it.copy(query = query, sections = if (query.isBlank()) emptyList() else it.sections) }
        queryFlow.value = query
    }

    fun openDetail(hit: TmdbHit) {
        mutableState.update { it.copy(detail = hit, detailInfo = null) }
        val client = client() ?: return
        screenModelScope.launch(Dispatchers.IO) {
            val info = runCatching { client.details(hit.id, hit.type) }.getOrNull()
            mutableState.update { if (it.detail?.id == hit.id) it.copy(detailInfo = info) else it }
        }
    }

    fun closeDetail() = mutableState.update { it.copy(detail = null, detailInfo = null) }

    fun findOnMySites(title: String) {
        closeDetail()
        setQuery(title)
        queryFlow.value = title
    }

    /** Library entries with their TMDB link (id + type) and year, so same-named shows aren't confused. */
    private suspend fun libraryIndex(): LibraryIndex {
        val links = handler.awaitList { tmdbQueries.getAllLinks() }.associateBy { it.anime_id }
        val years = handler.awaitList { tmdbQueries.getAllInfoYears() }.associate { it.anime_id to it.year?.toInt() }
        return LibraryIndex(
            getLibrary.await().map {
                val link = links[it.manga.id]
                LibraryEntryInfo(
                    title = it.manga.title,
                    year = years[it.manga.id],
                    tmdbId = link?.tmdb_id,
                    type = link?.let { l -> MediaType.entries.firstOrNull { t -> t.path == l.media_type } },
                )
            },
        )
    }

    fun isInLibrary(hit: TmdbHit) = state.value.library.contains(hit)

    private suspend fun search(query: String) {
        if (query.isEmpty()) {
            mutableState.update { it.copy(sections = emptyList()) }
            return
        }
        val library = withContext(Dispatchers.IO) { runCatching { libraryIndex() }.getOrDefault(LibraryIndex.EMPTY) }
        mutableState.update {
            it.copy(
                library = library,
                sections = Origin.entries.map { o -> Section(o) },
            )
        }
        coroutineScope {
            launch { searchTmdb(query, library) }
            launch { searchSources(query, library) }
        }
    }

    private fun setSection(origin: Origin, transform: (Section) -> Section) {
        mutableState.update { s -> s.copy(sections = s.sections.map { if (it.origin == origin) transform(it) else it }) }
    }

    private suspend fun searchTmdb(query: String, library: LibraryIndex) {
        val client = client()
        val hits = if (client == null) {
            emptyList()
        } else {
            withTimeoutOrNull(15_000) { runCatching { client.search(query) }.getOrDefault(emptyList()) }.orEmpty()
        }
        val items = TitleKey.merge(hits.sortedByDescending { it.popularity }, { it.title }, { it.year })
            .map { (h, _) ->
                FoundItem(
                    title = h.title,
                    year = h.year,
                    thumbnail = dev.lilrajoo.kansho.tmdb.TmdbImages.poster(h.posterPath),
                    inLibrary = library.contains(h),
                    hit = h,
                )
            }
        setSection(Origin.Tmdb) { it.copy(items = items, loading = false) }
    }

    private suspend fun searchSources(query: String, library: LibraryIndex) {
        val enabledLanguages = sourcePreferences.enabledLanguages().get()
        val disabled = sourcePreferences.disabledSources().get()
        val sources = sourceManager.getVisibleCatalogueSources()
            .filter { (it is WebSource) || (it.lang in enabledLanguages && "${it.id}" !in disabled) }
        val (sites, installed) = sources.partition { it is WebSource }
        val gate = Semaphore(5)
        val found = HashMap<Origin, MutableList<Pair<CatalogueSource, FoundItem>>>()

        suspend fun one(origin: Origin, source: CatalogueSource) = gate.withPermit {
            val items = withTimeoutOrNull(20_000) {
                runCatching {
                    val page = source.getSearchManga(1, query.sanitize(), source.getFilterList())
                    val locals = networkToLocal(page.mangas.take(12).map { it.toDomainManga(source.id) }.distinctBy { it.url })
                    locals.map {
                        FoundItem(
                            title = it.title,
                            year = null,
                            thumbnail = it.thumbnailUrl,
                            inLibrary = it.favorite || library.containsTitle(it.title),
                            mangaId = it.id,
                            sourceName = source.name,
                        )
                    }
                }.getOrDefault(emptyList())
            }.orEmpty()
            val merged = synchronized(found) {
                val list = found.getOrPut(origin) { mutableListOf() }
                items.forEach { list += source to it }
                TitleKey.merge(list.map { it.second }, { it.title }, { it.year })
                    .map { (first, dups) ->
                        first.copy(alsoIn = dups.mapNotNull { it.sourceName }.distinct())
                    }
            }
            setSection(origin) { it.copy(items = merged) }
        }

        coroutineScope {
            (installed.map { Origin.Sources to it } + sites.map { Origin.Websites to it })
                .map { (o, s) -> async { one(o, s) } }
                .forEach { it.await() }
        }
        setSection(Origin.Sources) { it.copy(loading = false) }
        setSection(Origin.Websites) { it.copy(loading = false) }
    }
}

private const val MAX_FILTER_PAGES = 4
private const val ROW_TARGET = 20

/** Rows stay for an hour so flipping tabs doesn't re-hit TMDB. */
object DiscoverCache {
    private const val TTL = 60 * 60 * 1000L
    private val map = java.util.concurrent.ConcurrentHashMap<String, Pair<Long, List<TmdbHit>>>()

    fun get(key: String, now: Long = System.currentTimeMillis()): List<TmdbHit>? =
        map[key]?.takeIf { now - it.first < TTL }?.second

    fun put(key: String, hits: List<TmdbHit>, now: Long = System.currentTimeMillis()) {
        map[key] = now to hits
    }
}
// <-- KANSHO
