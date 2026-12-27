package dev.lilrajoo.kansho.skipintro

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AssistChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import dev.lilrajoo.kansho.i18n.KSR
import eu.kanade.tachiyomi.ui.player.PlayerViewModel
import tachiyomi.presentation.core.components.material.padding
import tachiyomi.presentation.core.i18n.stringResource

// KANSHO -->
/** The mark buttons and the auto-skip switch, shown in the player's More sheet. */
@Composable
fun IntroTimesSection(viewModel: PlayerViewModel) {
    val times by viewModel.skip.introTimes.collectAsState()
    Text(text = stringResource(KSR.strings.skip_intro_title))
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(MaterialTheme.padding.small),
        verticalArrangement = Arrangement.spacedBy(MaterialTheme.padding.small),
    ) {
        Mark(KSR.strings.skip_mark_intro_start) { viewModel.skip.markIntro(SkipKind.Intro, true) }
        Mark(KSR.strings.skip_mark_intro_end) { viewModel.skip.markIntro(SkipKind.Intro, false) }
        Mark(KSR.strings.skip_mark_outro_start) { viewModel.skip.markIntro(SkipKind.Outro, true) }
        Mark(KSR.strings.skip_mark_outro_end) { viewModel.skip.markIntro(SkipKind.Outro, false) }
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text = stringResource(KSR.strings.skip_auto))
        Switch(checked = times.auto, onCheckedChange = viewModel.skip::setAutoSkipIntro)
    }
}

@Composable
private fun Mark(label: dev.icerock.moko.resources.StringResource, onClick: () -> Unit) {
    AssistChip(onClick = onClick, label = { Text(text = stringResource(label)) })
}
// <-- KANSHO
