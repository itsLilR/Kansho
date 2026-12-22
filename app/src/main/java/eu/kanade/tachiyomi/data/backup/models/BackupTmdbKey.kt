// KANSHO -->
package eu.kanade.tachiyomi.data.backup.models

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
// <-- KANSHO
