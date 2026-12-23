package eu.kanade.tachiyomi.ui.player.controls

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.lilrajoo.kansho.i18n.KSR
import dev.lilrajoo.kansho.player.UpNextCard
import tachiyomi.presentation.core.i18n.stringResource

// KANSHO -->
@Composable
fun UpNextOverlay(card: UpNextCard, onPlay: () -> Unit, onCancel: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.92f),
    ) {
        Column(modifier = Modifier.widthIn(min = 220.dp, max = 320.dp).padding(start = 16.dp, top = 12.dp, end = 12.dp, bottom = 8.dp)) {
            Text(
                text = stringResource(KSR.strings.up_next),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = card.title,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Row(
                modifier = Modifier.align(Alignment.End).padding(top = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                TextButton(onClick = onCancel) { Text(stringResource(KSR.strings.up_next_cancel)) }
                Button(onClick = onPlay) {
                    Text(card.seconds?.let { stringResource(KSR.strings.up_next_play_in, it) } ?: stringResource(KSR.strings.up_next_play))
                }
            }
        }
    }
}
// <-- KANSHO
