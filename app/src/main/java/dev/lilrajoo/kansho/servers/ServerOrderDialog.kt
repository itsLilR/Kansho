package dev.lilrajoo.kansho.servers

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.lilrajoo.kansho.i18n.KSR
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.i18n.stringResource
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

// KANSHO -->
/** The user's video server order for one website: tried top to bottom, with the next one used when a server fails. */
@Composable
fun ServerOrderDialog(sourceId: Long, siteName: String, onDismiss: () -> Unit) {
    val prefs = remember { Injekt.get<ServerPreferences>() }
    var order by remember { mutableStateOf(prefs.order(sourceId)) }
    val seen = remember { prefs.seen(sourceId) }
    var draft by remember { mutableStateOf("") }
    fun commit(new: List<String>) {
        order = new
        prefs.setOrder(sourceId, new)
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("$siteName · ${stringResource(KSR.strings.server_order)}") },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(MR.strings.action_ok)) } },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(stringResource(KSR.strings.server_order_summary), style = MaterialTheme.typography.bodySmall)
                if (order.isEmpty()) {
                    Text(
                        stringResource(KSR.strings.server_order_empty),
                        Modifier.padding(vertical = 8.dp),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                order.forEachIndexed { i, name ->
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("${i + 1}. $name", Modifier.weight(1f))
                        IconButton(onClick = { commit(ServerOrder.move(order, name, up = true)) }, enabled = i > 0) {
                            Icon(Icons.Filled.ArrowUpward, null)
                        }
                        IconButton(onClick = { commit(ServerOrder.move(order, name, up = false)) }, enabled = i < order.lastIndex) {
                            Icon(Icons.Filled.ArrowDownward, null)
                        }
                        IconButton(onClick = { commit(order - name) }) { Icon(Icons.Filled.Close, null) }
                    }
                }
                val suggestions = seen.filter { s -> order.none { it.equals(s, true) } }
                if (suggestions.isNotEmpty()) {
                    Text(
                        stringResource(KSR.strings.server_seen),
                        Modifier.padding(top = 8.dp),
                        style = MaterialTheme.typography.labelMedium,
                    )
                    androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        suggestions.forEach { name ->
                            androidx.compose.material3.AssistChip(onClick = { commit(order + name) }, label = { Text(name) })
                        }
                    }
                }
                OutlinedTextField(
                    value = draft,
                    onValueChange = { draft = it },
                    singleLine = true,
                    label = { Text(stringResource(KSR.strings.server_name_hint)) },
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                )
                TextButton(
                    onClick = {
                        val n = draft.trim()
                        if (n.isNotEmpty() && order.none { it.equals(n, true) }) commit(order + n)
                        draft = ""
                    },
                    enabled = draft.isNotBlank(),
                ) { Text(stringResource(KSR.strings.server_add)) }
            }
        },
    )
}
// <-- KANSHO
