package eu.kanade.tachiyomi.data.backup.restore.restorers

import android.content.Context
import eu.kanade.tachiyomi.data.backup.models.BackupExtension
import eu.kanade.tachiyomi.extension.util.ExtensionLoader
import java.io.File

class ExtensionsRestorer(
    private val context: Context,
) {

    // KANSHO -->
    /**
     * Installs the missing ones inside the app, so there is no install dialog for each. They still have to be trusted
     * like any other extension. Returns the names of those that couldn't be installed.
     */
    fun restoreExtensions(extensions: List<BackupExtension>): List<String> = extensions
        .filter { ExtensionLoader.getExtensionPackageInfoFromPkgName(context, it.pkgName) == null }
        .filterNot { install(it) }
        .map { it.pkgName }

    private fun install(extension: BackupExtension): Boolean {
        val file = File.createTempFile("extension", ".apk", context.cacheDir)
        return try {
            file.writeBytes(extension.apk)
            ExtensionLoader.installPrivateExtensionFile(context, file)
        } catch (_: Exception) {
            false
        } finally {
            file.delete()
        }
    }
    // <-- KANSHO
}
