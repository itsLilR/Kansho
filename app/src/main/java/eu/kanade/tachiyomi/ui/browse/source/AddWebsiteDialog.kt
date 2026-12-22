package eu.kanade.tachiyomi.ui.browse.source

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.lilrajoo.kansho.i18n.KSR
import dev.lilrajoo.kansho.web.WebViewRenderer
import dev.lilrajoo.kansho.websource.DetectionOutcome
import dev.lilrajoo.kansho.websource.DetectionReport
import dev.lilrajoo.kansho.websource.SiteConfig
import dev.lilrajoo.kansho.websource.SiteDetector
import dev.lilrajoo.kansho.websource.WebsiteStore
import dev.lilrajoo.kansho.websource.detectWebsite
import eu.kanade.tachiyomi.network.NetworkHelper
import kotlinx.coroutines.launch
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.i18n.stringResource
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

// KANSHO -->
private sealed interface AddState {
    data object Input : AddState
    data object Working : AddState
    data class Saved(val config: SiteConfig) : AddState
    data class Blocked(val url: String, val report: DetectionReport) : AddState
    data class Failed(val url: String, val reason: String, val report: DetectionReport) : AddState
}

/** Add a TV/movie website by URL. If detection fails, says so and offers to open the page in the browser. */
@Composable
fun AddWebsiteDialog(onDismiss: () -> Unit, onOpenInBrowser: (String) -> Unit, onTeach: (String) -> Unit = {}) {
    val scope = rememberCoroutineScope()
    var url by remember { mutableStateOf("") }
    var state by remember { mutableStateOf<AddState>(AddState.Input) }

    fun run() {
        val normalised = SiteDetector.normaliseUrl(url) ?: return
        state = AddState.Working
        scope.launch {
            state = when (val out = detectWebsite(Injekt.get<NetworkHelper>(), normalised, WebViewRenderer)) {
                is DetectionOutcome.Success -> {
                    Injekt.get<WebsiteStore>().save(out.config)
                    AddState.Saved(out.config)
                }
                is DetectionOutcome.Blocked -> AddState.Blocked(normalised, out.report)
                is DetectionOutcome.Failed -> AddState.Failed(normalised, out.reason, out.report)
            }
        }
    }

    AlertDialog(
        onDismissRequest = { if (state !is AddState.Working) onDismiss() },
        title = { Text(stringResource(KSR.strings.website_add)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                when (val s = state) {
                    AddState.Input -> OutlinedTextField(
                        value = url,
                        onValueChange = { url = it },
                        label = { Text(stringResource(KSR.strings.website_add_hint)) },
                        singleLine = true,
                    )
                    AddState.Working -> {
                        CircularProgressIndicator()
                        Text(stringResource(KSR.strings.website_detecting), Modifier.padding(top = 8.dp))
                    }
                    is AddState.Saved -> {
                        Text(stringResource(KSR.strings.website_saved, s.config.name))
                        Text(s.config.report.render(), Modifier.padding(top = 8.dp))
                    }
                    is AddState.Blocked -> {
                        Text(stringResource(KSR.strings.website_blocked))
                        Text(s.report.render(), Modifier.padding(top = 8.dp))
                    }
                    is AddState.Failed -> {
                        Text(stringResource(KSR.strings.website_failed))
                        Text(s.reason + "\n" + s.report.render(), Modifier.padding(top = 8.dp))
                    }
                }
            }
        },
        confirmButton = {
            when (val s = state) {
                AddState.Input -> TextButton(onClick = ::run, enabled = SiteDetector.normaliseUrl(url) != null) {
                    Text(stringResource(KSR.strings.website_detect))
                }
                AddState.Working -> Unit
                is AddState.Saved -> TextButton(onClick = onDismiss) { Text(stringResource(MR.strings.action_ok)) }
                // Blocked by a bot check, or couldn't be read: either way the page is opened in the browser.
                is AddState.Blocked, is AddState.Failed -> TextButton(onClick = {
                    onOpenInBrowser(if (s is AddState.Blocked) s.url else (s as AddState.Failed).url)
                    onDismiss()
                }) {
                    Text(stringResource(KSR.strings.website_open_browser))
                }
            }
        },
        dismissButton = {
            // Detection failed: teach Kanshō by tapping a show, an episode and the video once.
            (state as? AddState.Failed)?.let { f ->
                TextButton(onClick = {
                    onTeach(f.url)
                    onDismiss()
                }) { Text(stringResource(KSR.strings.website_teach)) }
            }
            if (state !is AddState.Working && state !is AddState.Saved) {
                TextButton(onClick = onDismiss) { Text(stringResource(MR.strings.action_cancel)) }
            }
        },
    )
}
// <-- KANSHO
