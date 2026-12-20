package eu.kanade.tachiyomi.ui.more

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import eu.kanade.presentation.more.NewUpdateScreen
import eu.kanade.presentation.util.Screen
import eu.kanade.tachiyomi.data.updater.AppUpdateDownloadJob
import eu.kanade.tachiyomi.data.updater.AppUpdateState
import eu.kanade.tachiyomi.data.updater.UpdateDownload
import eu.kanade.tachiyomi.util.system.openInBrowser

class NewUpdateScreen(
    private val versionName: String,
    private val changelogInfo: String,
    private val releaseLink: String,
    private val downloadLink: String,
) : Screen() {

    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val context = LocalContext.current
        val changelogInfoNoChecksum = remember {
            changelogInfo
        }
        // KANSHO -->
        val download by AppUpdateState.state.collectAsState()
        // A finished or failed download from an earlier visit may belong to another version: start clean
        androidx.compose.runtime.LaunchedEffect(Unit) {
            if (AppUpdateState.state.value !is UpdateDownload.Downloading) AppUpdateState.set(UpdateDownload.Idle)
        }
        val startDownload = {
            AppUpdateDownloadJob.start(
                context = context,
                url = downloadLink,
                title = versionName,
                interactive = true,
            )
        }
        // <-- KANSHO

        NewUpdateScreen(
            versionName = versionName,
            changelogInfo = changelogInfoNoChecksum,
            onOpenInBrowser = { context.openInBrowser(releaseLink) },
            onRejectUpdate = navigator::pop,
            // KANSHO -->
            // Stay on this screen: it shows the progress, then "Update now".
            download = download,
            onAcceptUpdate = startDownload,
            onCancelDownload = { AppUpdateDownloadJob.stop(context) },
            onRetry = startDownload,
            onInstallNow = { path -> AppUpdateDownloadJob.installNow(context, path, versionName) },
            // <-- KANSHO
        )
    }
}
