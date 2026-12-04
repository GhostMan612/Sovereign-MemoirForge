// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.

package com.sovereign.memoirforge.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.sovereign.memoirforge.core.StudioState
import com.sovereign.memoirforge.persona.PersonaFile
import com.sovereign.memoirforge.voice.OrbState

@Composable
fun PersonaSettingsScreen(
    state: StudioState, onEdit: (PersonaFile, String) -> Unit,
    onApply: () -> Unit, onDiscard: () -> Unit
) {
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)) {
        item {
            Text("Mind · Body · Soul", style = MaterialTheme.typography.headlineMedium)
            Text("Edits stay buffered until Apply. The resident engine is not unloaded or restarted.")
            Text("Phase 1 stores the persona and prefix hash. Free-form persona behavior is activated by the GGUF engine in WO-003.",
                style = MaterialTheme.typography.bodySmall)
        }
        PersonaFile.entries.forEach { kind ->
            item(key = kind.name) {
                OutlinedTextField(
                    value = state.personaDrafts[kind].orEmpty(),
                    onValueChange = { onEdit(kind, it) },
                    label = { Text(kind.fileName) },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 5, maxLines = 12, enabled = !state.loading
                )
            }
        }
        item {
            Text(if (state.personaDirty) "Unapplied edits" else "Persona applied", color = MaterialTheme.colorScheme.secondary)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = onApply, enabled = !state.loading && state.personaDirty && state.orb == OrbState.IDLE) { Text("Apply") }
                OutlinedButton(onClick = onDiscard, enabled = state.personaDirty) { Text("Discard edits") }
            }
            Text("Prefix SHA-256\n${state.prefixHash}", style = MaterialTheme.typography.bodySmall)
        }
    }
}
