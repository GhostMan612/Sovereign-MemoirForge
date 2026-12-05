// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.

package com.sovereign.memoirforge.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.paint
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.sovereign.memoirforge.ai.ModelCatalog
import com.sovereign.memoirforge.core.StudioState
import com.sovereign.memoirforge.persona.PersonaFile
import com.sovereign.memoirforge.voice.EchoMode
import com.sovereign.memoirforge.voice.OrbState
import com.sovereign.memoirforge.voice.VoiceOrbState

@Composable
fun PersonaSettingsScreen(
    state: StudioState, voice: VoiceOrbState, voiceAvailable: Boolean,
    onHandsFree: (Boolean) -> Unit, onEchoMode: (EchoMode) -> Unit, onSetupSpeech: () -> Unit,
    onEdit: (PersonaFile, String) -> Unit,
    onApply: () -> Unit, onDiscard: () -> Unit, onImportModel: () -> Unit
) {
    LazyColumn(Modifier.fillMaxSize().paint(painterResource(com.sovereign.memoirforge.R.drawable.bg_tab_settings), contentScale = ContentScale.Crop),
        contentPadding = PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)) {
        item {
            Text("Mind · Body · Soul", style = MaterialTheme.typography.headlineMedium)
            Text("Edits stay buffered until Apply. The resident engine is not unloaded or restarted.")
            Text("Apply re-encodes only the static KV prefix. Keystrokes never touch model weights.",
                style = MaterialTheme.typography.bodySmall)
        }
        item {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("INTERVIEW & READBACK", style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.secondary)
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("Hands-free interview", Modifier.weight(1f))
                        Switch(checked = voice.handsFree, onCheckedChange = onHandsFree,
                            enabled = !state.loading && (voiceAvailable || voice.handsFree))
                    }
                    Text("Echo mode", style = MaterialTheme.typography.titleSmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        EchoMode.entries.forEach { mode ->
                            FilterChip(state.echoMode == mode, { onEchoMode(mode) },
                                enabled = !state.loading && state.orb == OrbState.IDLE,
                                label = { Text(mode.name) })
                        }
                    }
                    Text("RAW reads original words. POLISHED reads the separate scene.", style = MaterialTheme.typography.bodySmall)
                    TextButton(onClick = onSetupSpeech, enabled = !state.loading && state.orb == OrbState.IDLE) {
                        Text("Offline speech setup")
                    }
                }
            }
        }
        item {
            val engine = state.engine
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("RESIDENT ENGINE", style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.secondary)
                    Text(engine.badge, style = MaterialTheme.typography.titleMedium)
                    Text(engine.modelName)
                    if (engine.modelBytes > 0) Text("${engine.modelBytes} bytes · ${engine.tier.name}")
                    Text("ctx ${engine.contextTokens} · threads ${engine.cpuThreads} · thermal ${engine.thermalStatus}")
                    Text("prefix ${engine.prefixTokens} tokens · ${engine.prefixMs} ms · cache " +
                        (if (engine.prefixCacheHit) "hit" else "miss") + " · loads ${engine.modelLoadCount}")
                    if (engine.lastTokensPerSecond > 0) Text(
                        "last turn ${engine.lastGeneratedTokens} tokens · ${engine.lastTokensPerSecond.format1()} tok/s · " +
                            "${engine.lastFirstTokenMs} ms first token · ${engine.lastSuffixMs} ms prefill · " +
                            "peak RSS ${engine.peakRssKiB} KiB"
                    )
                    engine.fallbackReason?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                    Button(onClick = onImportModel,
                        enabled = !state.loading && state.orb == OrbState.IDLE) {
                        Text("Import approved GGUF")
                    }
                    val approved = ModelCatalog.QWEN_2_5_0_5B_INSTRUCT
                    Text("${approved.displayName} · ${approved.license} · ${approved.sizeBytes} bytes",
                        style = MaterialTheme.typography.bodySmall)
                    Text("Import verifies GGUF magic, exact size, and SHA-256 before an atomic move into private storage.",
                        style = MaterialTheme.typography.bodySmall)
                }
            }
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

private fun Double.format1(): String = ((this * 10).toLong() / 10.0).toString()
