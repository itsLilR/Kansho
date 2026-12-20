package tachiyomi.data.manga

import android.content.Context
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import tachiyomi.domain.manga.model.CustomMangaInfo
import tachiyomi.domain.manga.repository.CustomMangaRepository
import java.io.File

class CustomMangaRepositoryImpl(
    context: Context,
    // KANSHO --> each profile has its own database, so its own ids: it needs its own edits file
    fileSuffix: String = "",
    // <-- KANSHO
) : CustomMangaRepository {
    private val editJson = File(context.getExternalFilesDir(null), "edits$fileSuffix.json")

    private val customMangaMap = fetchCustomData()

    override fun get(mangaId: Long) = customMangaMap[mangaId]

    private fun fetchCustomData(): MutableMap<Long, CustomMangaInfo> {
        if (!editJson.exists() || !editJson.isFile) return mutableMapOf()

        val json = try {
            Json.decodeFromString<MangaList>(
                editJson.bufferedReader().use { it.readText() },
            )
        } catch (e: Exception) {
            // KANSHO --> keep an unreadable file instead of overwriting it with an empty one on the next save
            runCatching { editJson.copyTo(File(editJson.parentFile, editJson.name + ".bak"), overwrite = true) }
            // <-- KANSHO
            null
        } ?: return mutableMapOf()

        val mangasJson = json.animes ?: return mutableMapOf()
        return mangasJson
            .mapNotNull { mangaJson ->
                val id = mangaJson.id ?: return@mapNotNull null
                id to mangaJson.toManga()
            }
            .toMap()
            .toMutableMap()
    }

    override fun set(mangaInfo: CustomMangaInfo) {
        if (
            mangaInfo.title == null &&
            mangaInfo.author == null &&
            mangaInfo.artist == null &&
            mangaInfo.thumbnailUrl == null &&
            mangaInfo.description == null &&
            mangaInfo.genre == null &&
            mangaInfo.status == null
        ) {
            customMangaMap.remove(mangaInfo.id)
        } else {
            customMangaMap[mangaInfo.id] = mangaInfo
        }
        saveCustomInfo()
    }

    private fun saveCustomInfo() {
        val jsonElements = customMangaMap.values.map { it.toJson() }
        // KANSHO --> removing the last custom entry must persist too
        editJson.delete()
        if (jsonElements.isNotEmpty()) {
            editJson.writeText(Json.encodeToString(MangaList(jsonElements)))
        }
        // <-- KANSHO
    }

    @Serializable
    data class MangaList(
        val animes: List<AnimeJson>? = null,
    )

    @Serializable
    data class AnimeJson(
        var id: Long? = null,
        val title: String? = null,
        val author: String? = null,
        val artist: String? = null,
        val thumbnailUrl: String? = null,
        val description: String? = null,
        val genre: List<String>? = null,
        val status: Long? = null,
    ) {

        fun toManga() = CustomMangaInfo(
            id = this@AnimeJson.id!!,
            title = this@AnimeJson.title?.takeUnless { it.isBlank() },
            author = this@AnimeJson.author,
            artist = this@AnimeJson.artist,
            thumbnailUrl = this@AnimeJson.thumbnailUrl,
            description = this@AnimeJson.description,
            genre = this@AnimeJson.genre,
            status = this@AnimeJson.status?.takeUnless { it == 0L },
        )
    }

    private fun CustomMangaInfo.toJson(): AnimeJson {
        return AnimeJson(
            id,
            title,
            author,
            artist,
            thumbnailUrl,
            description,
            genre,
            status,
        )
    }
}
