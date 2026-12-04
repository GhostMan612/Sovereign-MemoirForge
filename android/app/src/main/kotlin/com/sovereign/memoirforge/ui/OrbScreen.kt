// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.

package com.sovereign.memoirforge.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.sovereign.memoirforge.core.StudioState
import com.sovereign.memoirforge.data.GrillingPreset
import com.sovereign.memoirforge.data.SessionStatus
import com.sovereign.memoirforge.voice.EchoMode
import com.sovereign.memoirforge.voice.OrbState

@Composable
fun OrbScreen(
    state: StudioState, draft: String, capturing: Boolean, voiceAvailable: Boolean,
    onDraft: (String) -> Unit, onSubmit: () -> Unit, onMic: () -> Unit,
    onPreset: (GrillingPreset) -> Unit, onNewSession: (String) -> Unit, onEndSession: () -> Unit,
    onDistill: () -> Unit, onEchoMode: (EchoMode) -> Unit, onEcho: () -> Unit
) {
    var title by rememberSaveable { mutableStateOf("") }
    val idle = !state.loading && state.orb == OrbState.IDLE && !capturing
    val turns = state.vault.utterances.filter { it.sessionId == state.activeSessionId }
    LazyColumn(
        Modifier.fillMaxSize(), contentPadding = PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text("SOVEREIGN MEMOIRFORGE", style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary)
            Text("Your life. In your words.", style = MaterialTheme.typography.headlineMedium)
            Text("Private, offline, and rooted in the original.", style = MaterialTheme.typography.bodyMedium)
        }
        item {
            Box(Modifier.fillMaxWidth().height(142.dp), contentAlignment = Alignment.Center) {
                Box(Modifier.size(126.dp).clip(CircleShape).background(Brush.radialGradient(
                    listOf(if (capturing) Color(0xFF94C9C3) else Color(0xFFE5B985), Color(0xFF343444))
                )), contentAlignment = Alignment.Center) {
                    Text(if (capturing) "LISTENING" else state.orb.name,
                        color = Color.White, style = MaterialTheme.typography.labelLarge)
                }
            }
        }
        item {
            Text("Interview style", style = MaterialTheme.typography.titleMedium)
            GrillingPreset.entries.chunked(2).forEach { pair ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    pair.forEach { preset ->
                        FilterChip(selected = state.preset == preset, onClick = { onPreset(preset) },
                            enabled = idle && state.activeSessionId == null,
                            label = { Text(preset.name.lowercase().replaceFirstChar { it.uppercase() }) })
                    }
                }
            }
        }
        item {
            val session = state.vault.sessions.firstOrNull { it.id == state.activeSessionId }
            if (session == null) {
                OutlinedTextField(title, { title = it }, label = { Text("Session title") },
                    modifier = Modifier.fillMaxWidth(), singleLine = true, enabled = idle)
                TextButton(onClick = { onNewSession(title) }, enabled = idle && title.isNotBlank()) { Text("Start session") }
                if (state.vault.sessions.any { it.status == SessionStatus.TRANSCRIBED }) {
                    OutlinedButton(onClick = onDistill, enabled = idle) { Text("Distill latest ended session") }
                }
            } else {
                Text(session.title, style = MaterialTheme.typography.titleLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = onEndSession, enabled = idle) { Text("End session") }
                    Button(onClick = onDistill, enabled = idle && turns.isNotEmpty()) { Text("Distill to scene") }
                }
            }
        }
        item {
            OutlinedTextField(draft, onDraft, label = { Text("A memory, exactly as you remember it") },
                modifier = Modifier.fillMaxWidth(), minLines = 3,
                enabled = !capturing && !state.loading && state.orb in setOf(OrbState.IDLE, OrbState.LISTENING))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = onSubmit, enabled = idle && draft.isNotBlank()) { Text("Save turn") }
                OutlinedButton(onClick = onMic,
                    enabled = capturing || (idle && draft.isBlank() && voiceAvailable)) {
                    Text(if (capturing) "Finish dictation" else "Push to talk")
                }
            }
            Text(if (voiceAvailable) "Dictate, review the transcript, then Save turn. On-device speech only."
                else "On-device speech is unavailable here. Text input stays fully offline.",
                style = MaterialTheme.typography.bodySmall)
        }
        if (state.reply.isNotBlank()) item {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("ORB · ON-SCREEN REPLY", style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.secondary)
                    Text(state.reply)
                }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                EchoMode.entries.forEach { mode ->
                    FilterChip(state.echoMode == mode, { onEchoMode(mode) }, enabled = idle,
                        label = { Text(mode.name) })
                }
                TextButton(onClick = onEcho, enabled = idle && state.vault.utterances.isNotEmpty()) { Text("Preview") }
            }
            Text("Readback preview is text in Phase 1. Spoken playback and raw audio capture arrive in WO-002.",
                style = MaterialTheme.typography.bodySmall)
        }
        if (state.recall.isNotEmpty()) item {
            Text("Earlier memories · FTS5 recall", style = MaterialTheme.typography.titleMedium)
            state.recall.forEach { Text(it, style = MaterialTheme.typography.bodySmall) }
        }
        if (state.crutches.isNotEmpty()) item {
            Text("Craft notes · suggestions, not rewrites", style = MaterialTheme.typography.titleMedium)
            state.crutches.forEach { Text("${it.phrase}: ${it.coachingTip}", style = MaterialTheme.typography.bodySmall) }
        }
        item { Text("Live transcript · immutable sources", style = MaterialTheme.typography.titleMedium) }
        if (turns.isEmpty()) item { Text(state.prompt.ifBlank { "Start with a place you can still picture." }) }
        items(turns, key = { it.id }) { utterance ->
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp)) {
                    Text("${utterance.speaker} · turn #${utterance.id}", style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.secondary)
                    Text(utterance.verbatimText)
                }
            }
        }
        if (state.sensoryVerbs.isNotEmpty()) item {
            Text("Sensory verb shelf", style = MaterialTheme.typography.titleMedium)
            Text(state.sensoryVerbs.take(8).joinToString(" · ") { it.word },
                color = MaterialTheme.colorScheme.primary)
        }
    }
}
