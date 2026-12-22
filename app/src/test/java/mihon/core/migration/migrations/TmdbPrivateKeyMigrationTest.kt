// KANSHO -->
package mihon.core.migration.migrations

import io.kotest.matchers.shouldBe
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import mihon.core.migration.MigrationContext
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import tachiyomi.core.common.preference.InMemoryPreferenceStore.InMemoryPreference
import tachiyomi.core.common.preference.PreferenceStore
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.InjektScope
import uy.kohesive.injekt.api.addSingleton
import uy.kohesive.injekt.registry.default.DefaultRegistrar

class TmdbPrivateKeyMigrationTest {

    private lateinit var oldPref: InMemoryPreference<String>
    private lateinit var newPref: InMemoryPreference<String>

    @BeforeEach
    fun setup() {
        oldPref = InMemoryPreference("kansho_tmdb_key", null, "")
        newPref = InMemoryPreference("__PRIVATE_kansho_tmdb_key", null, "")
        val preferenceStore = mockk<PreferenceStore> {
            every { getString("kansho_tmdb_key", any()) } returns oldPref
            every { getObjectFromString<String>("__PRIVATE_kansho_tmdb_key", any(), any(), any()) } returns newPref
        }

        // Singletons can't be replaced, so every test needs its own scope
        Injekt = InjektScope(DefaultRegistrar())
        Injekt.addSingleton<PreferenceStore>(preferenceStore)
    }

    @Test
    fun `moves the saved key and deletes the old one`() = runTest {
        oldPref.set("mine")

        migrate() shouldBe true

        newPref.get() shouldBe "mine"
        oldPref.isSet() shouldBe false
    }

    @Test
    fun `does nothing without a saved key`() = runTest {
        migrate() shouldBe false

        newPref.isSet() shouldBe false
    }

    @Test
    fun `a key that is already private is kept`() = runTest {
        oldPref.set("old")
        newPref.set("new")

        migrate() shouldBe true

        newPref.get() shouldBe "new"
        oldPref.isSet() shouldBe false
    }

    private suspend fun migrate() = TmdbPrivateKeyMigration()(MigrationContext(dryrun = false))
}
// <-- KANSHO
