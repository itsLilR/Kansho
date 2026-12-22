// KANSHO -->
package eu.kanade.tachiyomi.data.backup.models

import dev.lilrajoo.kansho.tmdb.KeyVault
import dev.lilrajoo.kansho.tmdb.TmdbPreferences
import tachiyomi.core.common.preference.Preference

/**
 * Moves the user's TMDB key from the plain key used by older versions to the private one. A key that is already
 * private wins over the old one.
 *
 * @param keepLegacy false to drop the old key instead of moving it.
 */
fun List<BackupPreference>.withPrivateTmdbKey(keepLegacy: Boolean = true): List<BackupPreference> {
    val (legacy, others) = partition { it.key == TmdbPreferences.LEGACY_KEY }
    val privateKey = Preference.privateKey(TmdbPreferences.LEGACY_KEY)
    if (!keepLegacy || others.any { it.key == privateKey }) return others
    return others + legacy.map { it.copy(key = privateKey) }
}

/** The key as the user typed it: a backup is for restoring elsewhere, where the encrypted one can't be read. */
fun List<BackupPreference>.withReadableTmdbKey() = mapTmdbKey(KeyVault::open)

/** The key encrypted for this phone, as [TmdbPreferences] saves it. */
fun List<BackupPreference>.withSealedTmdbKey() = mapTmdbKey(KeyVault::seal)

private fun List<BackupPreference>.mapTmdbKey(change: (String) -> String): List<BackupPreference> {
    val privateKey = Preference.privateKey(TmdbPreferences.LEGACY_KEY)
    return map { pref ->
        val value = pref.value
        if (pref.key == privateKey && value is StringPreferenceValue) {
            pref.copy(value = StringPreferenceValue(change(value.value)))
        } else {
            pref
        }
    }
}
// <-- KANSHO
