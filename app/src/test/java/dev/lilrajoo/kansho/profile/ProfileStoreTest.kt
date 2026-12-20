package dev.lilrajoo.kansho.profile

import android.content.SharedPreferences
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import io.mockk.every
import io.mockk.mockk
import org.junit.jupiter.api.Test

// KANSHO -->
class ProfileStoreTest {

    private fun store(): ProfileStore {
        val data = mutableMapOf<String, String>()
        val editor = mockk<SharedPreferences.Editor>()
        every { editor.putString(any(), any()) } answers {
            data[firstArg()] = secondArg()
            editor
        }
        every { editor.commit() } returns true
        every { editor.apply() } returns Unit
        val prefs = mockk<SharedPreferences>()
        every { prefs.getString(any(), any()) } answers { data[firstArg()] ?: secondArg() }
        every { prefs.edit() } returns editor
        return ProfileStore(prefs)
    }

    @Test
    fun `default profile exists and keeps original db name`() {
        val s = store()
        s.activeId shouldBe ProfileStore.DEFAULT_ID
        s.suffix shouldBe ""
        s.databaseName("tachiyomi.animedb") shouldBe "tachiyomi.animedb"
    }

    @Test
    fun `create adds a profile and maps db name once active`() {
        val s = store()
        val p = s.add("  Sam ", "🦊")
        p.name shouldBe "Sam"
        s.profiles().map { it.id } shouldContainExactly listOf(ProfileStore.DEFAULT_ID, p.id)
        s.setActive(p.id) shouldBe true
        s.activeId shouldBe p.id
        s.suffix shouldBe "_${p.id}"
        s.databaseName("tachiyomi.animedb") shouldBe "tachiyomi_${p.id}.animedb"
        s.databaseName("tachiyomiEncrypted.animedb") shouldBe "tachiyomiEncrypted_${p.id}.animedb"
    }

    @Test
    fun `setActive rejects unknown and already active`() {
        val s = store()
        s.setActive("nope") shouldBe false
        s.setActive(ProfileStore.DEFAULT_ID) shouldBe false
    }

    @Test
    fun `update renames and changes avatar`() {
        val s = store()
        val p = s.add("A", "🙂")
        s.update(p.id, "B", "🐼")
        s.profiles().first { it.id == p.id }.let {
            it.name shouldBe "B"
            it.avatar shouldBe "🐼"
        }
    }

    @Test
    fun `delete removes profile and its databases but never default or active`() {
        val s = store()
        val p = s.add("A", "🙂")
        val deleted = mutableListOf<String>()
        s.delete(ProfileStore.DEFAULT_ID) { deleted += it }
        deleted.isEmpty() shouldBe true
        s.delete(p.id) { deleted += it }
        s.profiles().map { it.id } shouldContainExactly listOf(ProfileStore.DEFAULT_ID)
        deleted shouldContainExactly listOf("tachiyomi_${p.id}.animedb", "tachiyomiEncrypted_${p.id}.animedb")
        val q = s.add("B", "🙂")
        s.setActive(q.id)
        s.delete(q.id) { deleted += it }
        s.profiles().size shouldBe 2
    }
}
// <-- KANSHO
