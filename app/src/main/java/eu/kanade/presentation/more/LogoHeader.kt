package eu.kanade.presentation.more

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import eu.kanade.domain.ui.UiPreferences
import eu.kanade.domain.ui.model.AppIcon
import eu.kanade.tachiyomi.R
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.i18n.stringResource
import uy.kohesive.injekt.Injekt

@Composable
fun LogoHeader() {
    // KMK -->
    val uiPreferences by Injekt.injectLazy<UiPreferences>()
    val appIcon = uiPreferences.appIcon().get()
    val painter = when (appIcon) {
        AppIcon.DEFAULT -> painterResource(R.drawable.ic_launcher_monochrome)
        AppIcon.ANIKUN1 -> painterResource(R.drawable.ic_launcher_monochrome_anikun_1)
        AppIcon.ANIKUN2 -> painterResource(R.drawable.ic_launcher_monochrome_anikun_2)
        AppIcon.ANIKUN3 -> painterResource(R.drawable.ic_launcher_monochrome_anikun_3)
        AppIcon.ONIGIRI1 -> painterResource(R.drawable.ic_launcher_monochrome_onigiri)
        AppIcon.ONIGIRI2 -> painterResource(R.drawable.ic_launcher_monochrome_onigiri)
    }
    // KMK <--
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // KANSHO --> full-colour logo + name instead of the tinted launcher icon
        Image(
            painter = painterResource(R.drawable.kansho_logo),
            contentDescription = null,
            modifier = Modifier
                .padding(top = 40.dp)
                .size(88.dp),
        )
        Text(
            text = stringResource(MR.strings.app_name),
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(top = 12.dp, bottom = 32.dp),
        )
        // <-- KANSHO

        HorizontalDivider()
    }
}
