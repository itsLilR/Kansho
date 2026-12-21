package dev.lilrajoo.kansho

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

// KANSHO -->
/**
 * Text block shared by the Updates and History rows: title, then the episode line, then the
 * relative time, always with the same sizes and spacing.
 */
@Composable
fun KanshoRowText(
    title: String?,
    alpha: Float,
    time: String?,
    modifier: Modifier = Modifier,
    episode: @Composable () -> Unit,
) {
    Column(modifier = modifier) {
        if (title != null) {
            Text(
                text = title,
                color = LocalContentColor.current.copy(alpha = alpha),
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        episode()
        if (time != null) {
            Text(
                text = time,
                color = LocalContentColor.current.copy(alpha = alpha * 0.7f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(top = 2.dp),
            )
        }
    }
}
// <-- KANSHO
