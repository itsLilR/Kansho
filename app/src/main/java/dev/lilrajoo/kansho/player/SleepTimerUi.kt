package dev.lilrajoo.kansho.player

import android.text.format.DateUtils
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import dev.lilrajoo.kansho.i18n.KSR
import tachiyomi.presentation.core.i18n.stringResource

// KANSHO -->
/** Presets, in minutes, offered next to Off and End of episode. */
val SleepTimerMinutes = listOf(15, 30, 60)

/** Sleep timer choices: Off, End of episode, 15 / 30 / 60 min. */
@Composable
fun SleepTimerDialog(
    remainingSeconds: Int,
    atEnd: Boolean,
    onStartMinutes: (Int) -> Unit,
    onEndOfEpisode: () -> Unit,
    onOff: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(KSR.strings.sleep_timer_title)) },
        text = {
            Column(Modifier.fillMaxWidth()) {
                Choice(stringResource(KSR.strings.sleep_timer_off), remainingSeconds == 0 && !atEnd) {
                    onOff()
                    onDismiss()
                }
                Choice(stringResource(KSR.strings.sleep_timer_end_of_episode), atEnd) {
                    onEndOfEpisode()
                    onDismiss()
                }
                SleepTimerMinutes.forEach { min ->
                    Choice(stringResource(KSR.strings.sleep_timer_minutes, min), false) {
                        onStartMinutes(min)
                        onDismiss()
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(KSR.strings.sleep_timer_close)) }
        },
    )
}

@Composable
private fun Choice(label: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = onClick)
        Text(label)
    }
}

/** A small pill at the top of the player while a sleep timer is running. */
@Composable
fun SleepTimerIndicator(remainingSeconds: Int, atEnd: Boolean) {
    if (remainingSeconds <= 0 && !atEnd) return
    Box(Modifier.fillMaxSize().padding(top = 8.dp), contentAlignment = Alignment.TopCenter) {
        Text(
            text = if (atEnd) {
                stringResource(KSR.strings.sleep_timer_indicator_end)
            } else {
                stringResource(KSR.strings.sleep_timer_indicator, DateUtils.formatElapsedTime(remainingSeconds.toLong()))
            },
            color = Color.White,
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier
                .clip(MaterialTheme.shapes.large)
                .background(Color.Black.copy(alpha = 0.55f))
                .padding(horizontal = 10.dp, vertical = 4.dp),
        )
    }
}
// <-- KANSHO
