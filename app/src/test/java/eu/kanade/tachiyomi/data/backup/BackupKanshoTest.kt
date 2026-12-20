package eu.kanade.tachiyomi.data.backup

import eu.kanade.tachiyomi.data.backup.models.BackupKanshoEntry
import eu.kanade.tachiyomi.data.backup.models.BackupManga
import eu.kanade.tachiyomi.data.backup.models.BackupTmdbInfo
import io.kotest.matchers.shouldBe
import kotlinx.serialization.decodeFromByteArray
import kotlinx.serialization.encodeToByteArray
import kotlinx.serialization.protobuf.ProtoBuf
import org.junit.jupiter.api.Test

// KANSHO -->
class BackupKanshoTest {

    private val proto = ProtoBuf

    @Test
    fun `kansho data round-trips through protobuf`() {
        val kansho = BackupKanshoEntry(
            autoDone = true,
            pinned = true,
            rating = 2,
            tmdbId = 1399,
            tmdbType = "tv",
            info = BackupTmdbInfo(
                backdropUrl = "https://x/b.jpg",
                year = 2011,
                rating = 8.4,
                voteCount = 20000,
                originCountry = "US",
                castNames = "A, B",
                applied = true,
                prevTitle = "Old title",
                prevThumbnail = "https://x/t.jpg",
                prevDescription = "Old description",
                prevGenre = "Drama",
            ),
        )
        val decoded = proto.decodeFromByteArray<BackupManga>(
            proto.encodeToByteArray(BackupManga(source = 1, url = "/a", kansho = kansho)),
        )
        decoded.kansho shouldBe kansho
    }

    @Test
    fun `old backups without kansho data still decode`() {
        val decoded = proto.decodeFromByteArray<BackupManga>(
            proto.encodeToByteArray(BackupManga(source = 1, url = "/a")),
        )
        decoded.kansho shouldBe null
    }
}
// <-- KANSHO
