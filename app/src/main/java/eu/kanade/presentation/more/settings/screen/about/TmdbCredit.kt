package eu.kanade.presentation.more.settings.screen.about

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import dev.lilrajoo.kansho.i18n.KSR
import eu.kanade.tachiyomi.R
import tachiyomi.presentation.core.i18n.stringResource

/**
 * TMDB's logo with its required notice. The logo stays in its own colours and proportions, and smaller than
 * Kanshō's logo at the top of the screen, as TMDB's rules ask: https://developer.themoviedb.org/docs/faq
 */
@Composable
internal fun TmdbCredit(onClick: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Image(
            painter = painterResource(R.drawable.tmdb_logo),
            contentDescription = "TMDB",
            modifier = Modifier.height(16.dp),
        )
        Text(
            text = stringResource(KSR.strings.tmdb_attribution),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
