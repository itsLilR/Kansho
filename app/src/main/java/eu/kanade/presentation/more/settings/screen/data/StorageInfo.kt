package eu.kanade.presentation.more.settings.screen.data

import android.text.format.Formatter
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import eu.kanade.tachiyomi.util.storage.DiskUtil
import tachiyomi.core.common.util.lang.withIOContext
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.components.material.padding
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.theme.header
import tachiyomi.presentation.core.util.secondaryItemAlpha
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import java.io.File

// KANSHO --> show only what Kanshō itself uses, not the phone's whole storage
@Composable
fun StorageInfo(
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var usage by remember { mutableStateOf<KanshoStorageUsage?>(null) }
    LaunchedEffect(Unit) {
        usage = withIOContext { KanshoStorageUsage.measure(context) }
    }

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(MaterialTheme.padding.extraSmall),
    ) {
        Text(text = "Kanshō storage", style = MaterialTheme.typography.header)
        val u = usage
        if (u == null) {
            Text("Calculating…", modifier = Modifier.secondaryItemAlpha(), style = MaterialTheme.typography.bodySmall)
            return@Column
        }
        fun size(bytes: Long) = Formatter.formatFileSize(context, bytes)
        Text(
            text = "Total: ${size(u.total)}",
            style = MaterialTheme.typography.bodyMedium,
        )
        Text(
            text = "App ${size(u.app)} · Data ${size(u.data)} · Cache ${size(u.cache)} · Downloads & backups ${size(u.files)}",
            modifier = Modifier.secondaryItemAlpha(),
            style = MaterialTheme.typography.bodySmall,
        )
    }
}

private data class KanshoStorageUsage(val app: Long, val data: Long, val cache: Long, val files: Long) {
    val total get() = app + data + cache + files

    companion object {
        fun measure(context: android.content.Context): KanshoStorageUsage {
            var app = 0L
            var data = 0L
            var cache = 0L
            runCatching {
                val ssm = context.getSystemService(android.app.usage.StorageStatsManager::class.java)
                val stats = ssm.queryStatsForPackage(
                    android.os.storage.StorageManager.UUID_DEFAULT,
                    context.packageName,
                    android.os.Process.myUserHandle(),
                )
                app = stats.appBytes
                // dataBytes includes the cache; split it out
                cache = stats.cacheBytes
                data = (stats.dataBytes - stats.cacheBytes).coerceAtLeast(0)
            }
            val base = runCatching {
                Injekt.get<tachiyomi.domain.storage.service.StorageManager>().getDownloadsDirectory()?.parentFile
            }.getOrNull()
            return KanshoStorageUsage(app, data, cache, base?.let(::dirSize) ?: 0L)
        }

        private fun dirSize(dir: com.hippo.unifile.UniFile): Long =
            dir.listFiles().orEmpty().sumOf { if (it.isDirectory) dirSize(it) else it.length() }
    }
}

@Suppress("unused")
@Composable
private fun PhoneStorageInfo(
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val storages = remember { DiskUtil.getExternalStorages(context) }

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(MaterialTheme.padding.small),
    ) {
        storages.forEach {
            StorageInfo(it)
        }
    }
}
// <-- KANSHO

@Composable
private fun StorageInfo(
    file: File,
) {
    val context = LocalContext.current

    val available = remember(file) { DiskUtil.getAvailableStorageSpace(file) }
    val availableText = remember(available) { Formatter.formatFileSize(context, available) }
    val total = remember(file) { DiskUtil.getTotalStorageSpace(file) }
    val totalText = remember(total) { Formatter.formatFileSize(context, total) }

    Column(
        verticalArrangement = Arrangement.spacedBy(MaterialTheme.padding.extraSmall),
    ) {
        Text(
            text = file.absolutePath,
            style = MaterialTheme.typography.header,
        )

        LinearProgressIndicator(
            modifier = Modifier
                .clip(MaterialTheme.shapes.small)
                .fillMaxWidth()
                .height(12.dp),
            progress = { (1 - (available / total.toFloat())) },
        )

        Text(
            text = stringResource(MR.strings.available_disk_space_info, availableText, totalText),
            modifier = Modifier.secondaryItemAlpha(),
            style = MaterialTheme.typography.bodySmall,
        )
    }
}
