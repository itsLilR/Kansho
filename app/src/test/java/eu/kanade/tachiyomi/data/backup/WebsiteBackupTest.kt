// KANSHO -->
package eu.kanade.tachiyomi.data.backup

import android.content.Context
import android.content.SharedPreferences
import dev.lilrajoo.kansho.websource.SiteConfig
import dev.lilrajoo.kansho.websource.WebsiteStore
import eu.kanade.tachiyomi.data.backup.create.BackupOptions
import eu.kanade.tachiyomi.data.backup.models.Backup
import eu.kanade.tachiyomi.data.backup.models.BackupExtension
import eu.kanade.tachiyomi.data.backup.restore.RestoreOptions
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import io.mockk.every
import io.mockk.mockk
import kotlinx.serialization.protobuf.ProtoBuf
import org.junit.jupiter.api.Test

class WebsiteBackupTest {

    private val one = SiteConfig(1, "One", "https://one.example", listingUrl = "https://one.example/tv", tvUrl = "https://one.example/tv")
    private val two = SiteConfig(2, "Two", "https://two.example", listingUrl = "https://two.example")

    @Test
    fun `added websites and extensions survive a backup file`() {
        val apk = byteArrayOf(1, 2, 3)
        val from = store().apply {
            save(one)
            save(two)
        }
        val file = ProtoBuf.encodeToByteArray(
            Backup.serializer(),
            Backup(backupWebsites = from.export(), backupExtensions = listOf(BackupExtension("ext.example", apk))),
        )
        val backup = ProtoBuf.decodeFromByteArray(Backup.serializer(), file)
        backup.backupExtensions shouldBe listOf(BackupExtension("ext.example", apk))
        store().apply { restore(backup.backupWebsites) }.sites.value.shouldContainExactly(one, two)
    }

    @Test
    fun `a backup from before this has no websites and changes nothing`() {
        val backup = ProtoBuf.decodeFromByteArray(Backup.serializer(), ProtoBuf.encodeToByteArray(Backup.serializer(), Backup()))
        store().apply {
            save(one)
            restore(backup.backupWebsites)
        }.sites.value.shouldContainExactly(one)
    }

    @Test
    fun `restoring keeps other sites, updates the same one and skips unreadable ones`() {
        val renamed = one.copy(name = "Renamed")
        val texts = store().apply { save(renamed) }.export() + "nonsense"
        store().apply {
            save(one)
            save(two)
            restore(texts)
        }.sites.value.shouldContainExactly(renamed, two)
    }

    @Test
    fun `the extensions choice reaches the job`() {
        BackupOptions.fromBooleanArray(BackupOptions(extensions = true).asBooleanArray()).extensions shouldBe true
        RestoreOptions.fromBooleanArray(RestoreOptions(extensions = true).asBooleanArray()).extensions shouldBe true
    }

    private fun store(): WebsiteStore {
        val prefs = mockk<SharedPreferences>(relaxed = true) { every { getString(any(), any()) } returns null }
        return WebsiteStore(mockk<Context> { every { getSharedPreferences(any(), any()) } returns prefs })
    }
}
// <-- KANSHO
