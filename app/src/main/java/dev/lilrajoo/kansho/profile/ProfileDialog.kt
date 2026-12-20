package dev.lilrajoo.kansho.profile

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import dev.lilrajoo.kansho.i18n.KSR
import tachiyomi.presentation.core.i18n.stringResource

// KANSHO -->
@Composable
fun ProfileDialog(store: ProfileStore, onDismiss: () -> Unit) {
    val context = LocalContext.current
    var version by remember { mutableStateOf(0) }
    var newName by remember { mutableStateOf("") }
    var avatar by remember { mutableStateOf(ProfileStore.AVATARS.first()) }
    var editing by remember { mutableStateOf<String?>(null) }
    val profiles = remember(version) { store.profiles() }
    val activeId = remember(version) { store.activeId }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(KSR.strings.profile_switch)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                profiles.forEach { p ->
                    Row(
                        Modifier.fillMaxWidth().clickable { store.switchTo(context, p.id) }.padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text("${p.avatar}  ${p.name}" + if (p.id == activeId) "  ✓" else "")
                        TextButton(
                            onClick = {
                                editing = p.id
                                newName = p.name
                                avatar = p.avatar
                            },
                        ) { Text(stringResource(KSR.strings.profile_edit)) }
                        if (p.id != ProfileStore.DEFAULT_ID && p.id != activeId) {
                            TextButton(onClick = {
                                store.deleteFiles(context, p.id)
                                store.delete(p.id) { context.deleteDatabase(it) }
                                version++
                            }) {
                                Text(stringResource(KSR.strings.profile_delete))
                            }
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ProfileStore.AVATARS.forEach { a ->
                        Text(
                            a + if (a == avatar) "•" else "",
                            Modifier.clickable { avatar = a },
                        )
                    }
                }
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    label = { Text(stringResource(KSR.strings.profile_new)) },
                    singleLine = true,
                )
                Text(stringResource(KSR.strings.profile_switching_note), style = androidx.compose.material3.MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    if (newName.isNotBlank()) {
                        editing?.let { store.update(it, newName, avatar) } ?: store.add(newName, avatar)
                        editing = null
                        newName = ""
                        version++
                    } else {
                        onDismiss()
                    }
                },
            ) { Text("OK") }
        },
    )
}
// <-- KANSHO
