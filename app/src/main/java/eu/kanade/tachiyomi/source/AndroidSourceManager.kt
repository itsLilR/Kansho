@file:Suppress("PropertyName")

package eu.kanade.tachiyomi.source

import android.content.Context
import dev.lilrajoo.kansho.websource.WebSource
import dev.lilrajoo.kansho.websource.WebsiteStore
import eu.kanade.domain.source.service.SourcePreferences
import eu.kanade.tachiyomi.data.download.DownloadManager
import eu.kanade.tachiyomi.extension.ExtensionManager
import eu.kanade.tachiyomi.network.NetworkHelper
import eu.kanade.tachiyomi.source.online.HttpSource
import eu.kanade.tachiyomi.source.online.all.MergedSource
import exh.source.BlacklistedSources
import exh.source.MERGED_SOURCE_ID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import tachiyomi.domain.manga.interactor.GetMergedReferencesById
import tachiyomi.domain.source.model.StubSource
import tachiyomi.domain.source.repository.StubSourceRepository
import tachiyomi.domain.source.service.SourceManager
import tachiyomi.source.local.LocalSource
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import uy.kohesive.injekt.injectLazy
import java.util.concurrent.ConcurrentHashMap

class AndroidSourceManager(
    private val context: Context,
    private val extensionManager: ExtensionManager,
    private val sourceRepository: StubSourceRepository,
) : SourceManager {

    private val _isInitialized = MutableStateFlow(false)
    override val isInitialized: StateFlow<Boolean> = _isInitialized.asStateFlow()

    private val downloadManager: DownloadManager by injectLazy()

    private val scope = CoroutineScope(Job() + Dispatchers.IO)

    private val sourcesMapFlow = MutableStateFlow(ConcurrentHashMap<Long, Source>())

    private val stubSourcesMap = ConcurrentHashMap<Long, StubSource>()

    override val catalogueSources: Flow<List<CatalogueSource>> = sourcesMapFlow.map {
        it.values.filterIsInstance<CatalogueSource>()
    }

    // SY -->
    private val sourcePreferences: SourcePreferences by injectLazy()
    // SY <--
    // KANSHO -->
    private val websiteStore: WebsiteStore by injectLazy()
    private val network: NetworkHelper by injectLazy()
    private val websiteLists by lazy { dev.lilrajoo.kansho.websource.ListCache(context.cacheDir.resolve("kansho_lists")) }
    // <-- KANSHO
    // KMK -->
    private val getMergedReferencesById: GetMergedReferencesById by injectLazy()
    // KMK <--

    init {
        scope.launch {
            // KANSHO -->
            kotlinx.coroutines.flow.combine(
                extensionManager.installedExtensionsFlow,
                websiteStore.sites,
            ) { extensions, sites -> extensions to sites }
                // <-- KANSHO
                .collectLatest { (extensions, websites) ->
                    val mutableMap = ConcurrentHashMap<Long, Source>(
                        mapOf(
                            LocalSource.ID to LocalSource(
                                context,
                                Injekt.get(),
                                Injekt.get(),
                                // SY -->
                                sourcePreferences.allowLocalSourceHiddenFolders()::get,
                                // SY <--
                                // AY -->
                                Injekt.get(),
                                Injekt.get(),
                                Injekt.get(),
                                // <-- AY
                            ),
                        ),
                    ).apply {
                        // SY -->
                        put(MERGED_SOURCE_ID, MergedSource())
                        // SY <--
                    }
                    extensions.forEach { extension ->
                        extension.sources.forEach {
                            mutableMap[it.id] = it
                            registerStubSource(StubSource.from(it))
                        }
                    }
                    // KANSHO -->
                    websites.forEach { site ->
                        runCatching { WebSource(site, network.client, dev.lilrajoo.kansho.tmdb.TmdbListFallback(), dev.lilrajoo.kansho.web.WebViewRenderer, onConfigUpdated = { cfg -> runCatching { Injekt.get<dev.lilrajoo.kansho.websource.WebsiteStore>().save(cfg) } }, saved = websiteLists) }.getOrNull()?.let {
                            mutableMap[it.id] = it
                            // Remembered like an extension's, so its shows keep a name if the site goes away.
                            registerStubSource(StubSource(id = it.id, lang = it.lang, name = it.name))
                        }
                    }
                    // <-- KANSHO
                    sourcesMapFlow.value = mutableMap
                    _isInitialized.value = true
                }
        }

        scope.launch {
            sourceRepository.subscribeAll()
                .collectLatest { sources ->
                    val mutableMap = stubSourcesMap.toMutableMap()
                    sources.forEach {
                        mutableMap[it.id] = it
                    }
                }
        }
    }

    override fun get(sourceKey: Long): Source? {
        return sourcesMapFlow.value[sourceKey]
    }

    override fun getOrStub(sourceKey: Long): Source {
        return sourcesMapFlow.value[sourceKey] ?: stubSourcesMap.getOrPut(sourceKey) {
            runBlocking { createStubSource(sourceKey) }
        }
    }

    override fun getOnlineSources() = sourcesMapFlow.value.values.filterIsInstance<HttpSource>()

    override fun getCatalogueSources() = sourcesMapFlow.value.values.filterIsInstance<CatalogueSource>()

    override fun getStubSources(): List<StubSource> {
        val onlineSourceIds = getOnlineSources().map { it.id }
        return stubSourcesMap.values.filterNot { it.id in onlineSourceIds }
    }

    // SY -->
    override fun getVisibleOnlineSources() = sourcesMapFlow.value.values
        .filterIsInstance<HttpSource>()
        .filter {
            it.id !in BlacklistedSources.HIDDEN_SOURCES
        }

    override fun getVisibleCatalogueSources() = sourcesMapFlow.value.values
        .filterIsInstance<CatalogueSource>()
        .filter {
            it.id !in BlacklistedSources.HIDDEN_SOURCES
        }
    // SY <--

    // KMK -->
    override suspend fun getMergedSources(mangaId: Long): List<Source> {
        val sources = getMergedReferencesById.await(mangaId)
        return sources.distinctBy { it.mangaSourceId }
            .map { getOrStub(it.mangaSourceId) }
    }
    // KMK <--

    private fun registerStubSource(source: StubSource) {
        scope.launch {
            val dbSource = sourceRepository.getStubSource(source.id)
            if (dbSource == source) return@launch
            sourceRepository.upsertStubSource(source.id, source.lang, source.name)
            if (dbSource != null) {
                downloadManager.renameSource(dbSource, source)
            }
        }
    }

    private suspend fun createStubSource(id: Long): StubSource {
        sourceRepository.getStubSource(id)?.let {
            return it
        }
        extensionManager.getSourceData(id)?.let {
            registerStubSource(it)
            return it
        }
        // KANSHO -->
        // A web site removed or re-added before its name was remembered: name it after its shows' host.
        siteNameFromShows(id)?.let {
            val stub = StubSource(id = id, lang = "", name = it)
            registerStubSource(stub)
            return stub
        }
        // <-- KANSHO
        return StubSource(id = id, lang = "", name = "")
    }

    // KANSHO -->
    private suspend fun siteNameFromShows(id: Long): String? = runCatching {
        Injekt.get<tachiyomi.domain.manga.repository.MangaRepository>().getMangaBySourceId(id)
            .firstNotNullOfOrNull { m -> m.url.toHttpUrlOrNull()?.host?.removePrefix("www.") }
    }.getOrNull()
    // <-- KANSHO
}
