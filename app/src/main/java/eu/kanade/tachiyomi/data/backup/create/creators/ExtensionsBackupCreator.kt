package eu.kanade.tachiyomi.data.backup.create.creators

import android.content.Context
import eu.kanade.tachiyomi.data.backup.models.BackupExtension
import eu.kanade.tachiyomi.extension.ExtensionManager
import eu.kanade.tachiyomi.extension.util.ExtensionLoader
import logcat.LogPriority
import tachiyomi.core.common.util.system.logcat
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import java.io.File

class ExtensionsBackupCreator(
    private val context: Context,
    private val extensionManager: ExtensionManager = Injekt.get(),
) {

    operator fun invoke(): List<BackupExtension> {
        // KANSHO -->
        // Also finds the ones installed inside the app only. One that can't be read must not cost the whole backup.
        return extensionManager.installedExtensions.mapNotNull {
            try {
                val info = ExtensionLoader.getExtensionPackageInfoFromPkgName(context, it.pkgName)!!.applicationInfo!!
                BackupExtension(it.pkgName, File(info.publicSourceDir).readBytes())
            } catch (e: Exception) {
                logcat(LogPriority.WARN, e) { "Extension left out of the backup: ${it.pkgName}" }
                null
            }
        }
        // <-- KANSHO
    }
}
