// KANSHO -->
package mihon.core.migration.migrations

import dev.lilrajoo.kansho.tmdb.TmdbPreferences
import mihon.core.migration.Migration
import mihon.core.migration.MigrationContext
import tachiyomi.core.common.preference.PreferenceStore

/** Moves the user's TMDB key to a private preference key so that it is left out of backups without private settings. */
class TmdbPrivateKeyMigration : Migration {
    override val version = 41f

    override suspend fun invoke(migrationContext: MigrationContext): Boolean {
        val store = migrationContext.get<PreferenceStore>() ?: return false

        val oldPref = store.getString(TmdbPreferences.LEGACY_KEY, "")
        if (!oldPref.isSet()) return false

        val newPref = TmdbPreferences(store).apiKey()
        if (newPref.get().isBlank()) newPref.set(oldPref.get())
        oldPref.delete()

        return true
    }
}
// <-- KANSHO
