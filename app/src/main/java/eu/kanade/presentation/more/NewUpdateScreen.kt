package eu.kanade.presentation.more

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.NewReleases
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.PreviewLightDark
import dev.lilrajoo.kansho.i18n.KSR
import eu.kanade.presentation.manga.components.MarkdownRender
import eu.kanade.presentation.theme.TachiyomiPreviewTheme
import eu.kanade.tachiyomi.data.updater.AppUpdateState
import eu.kanade.tachiyomi.data.updater.UpdateDownload
import org.intellij.markdown.flavours.gfm.GFMFlavourDescriptor
import tachiyomi.i18n.MR
import tachiyomi.i18n.sy.SYMR
import tachiyomi.presentation.core.components.material.padding
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.screens.InfoScreen

@Composable
fun NewUpdateScreen(
    versionName: String,
    changelogInfo: String,
    onOpenInBrowser: () -> Unit,
    onRejectUpdate: () -> Unit,
    onAcceptUpdate: () -> Unit,
    // KANSHO -->
    download: UpdateDownload = UpdateDownload.Idle,
    onCancelDownload: () -> Unit = {},
    onRetry: () -> Unit = {},
    onInstallNow: (String) -> Unit = {},
    // <-- KANSHO
) {
    // KANSHO -->
    val busy = download is UpdateDownload.Downloading
    // <-- KANSHO
    InfoScreen(
        icon = Icons.Outlined.NewReleases,
        headingText = stringResource(MR.strings.update_check_notification_update_available),
        subtitleText = stringResource(SYMR.strings.latest_, versionName),
        // KANSHO -->
        acceptText = when (download) {
            is UpdateDownload.Done -> stringResource(KSR.strings.update_now)
            is UpdateDownload.Failed -> stringResource(KSR.strings.update_retry)
            is UpdateDownload.Downloading -> stringResource(KSR.strings.update_downloading)
            UpdateDownload.Idle -> stringResource(MR.strings.update_check_confirm)
        },
        onAcceptClick = {
            when (download) {
                is UpdateDownload.Done -> onInstallNow(download.path)
                is UpdateDownload.Failed -> onRetry()
                is UpdateDownload.Downloading -> {}
                UpdateDownload.Idle -> onAcceptUpdate()
            }
        },
        rejectText = if (busy) stringResource(KSR.strings.update_cancel) else stringResource(MR.strings.action_not_now),
        onRejectClick = if (busy) onCancelDownload else onRejectUpdate,
        // <-- KANSHO
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = MaterialTheme.padding.large),
        ) {
            // KANSHO -->
            when (download) {
                is UpdateDownload.Downloading -> {
                    if (download.totalBytes > 0) {
                        LinearProgressIndicator(progress = { download.fraction }, modifier = Modifier.fillMaxWidth())
                        Text(
                            stringResource(
                                KSR.strings.update_progress,
                                AppUpdateState.megabytes(download.doneBytes),
                                AppUpdateState.megabytes(download.totalBytes),
                            ),
                            style = MaterialTheme.typography.bodySmall,
                        )
                    } else {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }
                }
                is UpdateDownload.Failed -> Text(
                    stringResource(KSR.strings.update_failed, download.message ?: "?"),
                    color = MaterialTheme.colorScheme.error,
                )
                else -> {}
            }
            // <-- KANSHO
            MarkdownRender(
                content = changelogInfo.trimIndent(),
                flavour = GFMFlavourDescriptor(),
            )

            TextButton(
                onClick = onOpenInBrowser,
                modifier = Modifier.padding(top = MaterialTheme.padding.small),
            ) {
                Text(text = stringResource(MR.strings.update_check_open))
                Spacer(modifier = Modifier.width(MaterialTheme.padding.extraSmall))
                Icon(imageVector = Icons.AutoMirrored.Outlined.OpenInNew, contentDescription = null)
            }
        }
    }
}

@PreviewLightDark
@Composable
private fun NewUpdateScreenPreview() {
    TachiyomiPreviewTheme {
        NewUpdateScreen(
            versionName = "v0.99.9",
            changelogInfo = """
                ## Yay
                Foobar

                ### More info
                - Hello
                - World
            """.trimIndent(),
            onOpenInBrowser = {},
            onRejectUpdate = {},
            onAcceptUpdate = {},
        )
    }
}
