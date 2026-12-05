// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.

package com.sovereign.memoirforge.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.sovereign.memoirforge.ai.EngineKind
import com.sovereign.memoirforge.core.StudioState
import com.sovereign.memoirforge.data.GrillingPreset
import com.sovereign.memoirforge.data.SessionStatus
import com.sovereign.memoirforge.voice.EchoMode
import com.sovereign.memoirforge.voice.OrbState
import com.sovereign.memoirforge.voice.VoiceOrbState

@Composable
fun OrbScreen(
    state: StudioState, voice: VoiceOrbState, draft: String, voiceAvailable: Boolean,
    onDraft: (String) -> Unit, onSubmit: () -> Unit, onMic: () -> Unit,
    onOrbTap: () -> Unit, onHandsFree: (Boolean) -> Unit, onStop: () -> Unit,
    onSetupSpeech: () -> Unit, onRetry: () -> Unit,
    onPreset: (GrillingPreset) -> Unit, onNewSession: (String) -> Unit, onEndSession: () -> Unit,
    onDistill: () -> Unit, onEchoMode: (EchoMode) -> Unit, onEcho: () -> Unit
) {
    var title by rememberSaveable { mutableStateOf("") }
    val idle = !state.loading && state.orb == OrbState.IDLE
    val sessionEditable = idle && voice.pendingClip == null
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
            Text(state.engine.badge, color = if (state.engine.ready)
                MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary,
                style = MaterialTheme.typography.labelLarge)
            if (state.engine.lastTurnEngine != null) Text(
                if (state.engine.lastTurnEngine == EngineKind.LLAMA_CPP)
                    "Last route · native GGUF constrained sampling"
                else "Last route · deterministic fallback" +
                    (state.engine.fallbackReason?.let { " · $it" } ?: ""),
                style = MaterialTheme.typography.bodySmall)
        }
        item {
            Box(Modifier.fillMaxWidth().height(142.dp), contentAlignment = Alignment.Center) {
                val orbColor = when (voice.orb) {
                    OrbState.LISTENING -> Color(0xFF94C9C3)
                    OrbState.EVALUATING -> Color(0xFFB8A2EB)
                    OrbState.SPEAKING -> Color(0xFFF2A46D)
                    OrbState.DISTILL -> Color(0xFF86B4EF)
                    OrbState.IDLE -> Color(0xFFE5B985)
                }
                Box(Modifier.size(126.dp).clip(CircleShape)
                    .semantics { contentDescription = "Voice orb. ${voice.orb}. Tap to interrupt or record." }
                    .clickable(enabled = !state.loading, onClick = onOrbTap).background(Brush.radialGradient(
                    listOf(orbColor, Color(0xFF343444))
                )), contentAlignment = Alignment.Center) {
                    Text(state.orb.name,
                        color = Color.White, style = MaterialTheme.typography.labelLarge)
                }
            }
        }
        item {
            Text(voice.status, style = MaterialTheme.typography.bodySmall)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically) {
                Text("Hands-free interview")
                Switch(checked = voice.handsFree, onCheckedChange = onHandsFree,
                    enabled = !state.loading && (voiceAvailable || voice.handsFree))
            }
            if (voice.orb != OrbState.IDLE) OutlinedButton(onClick = onStop) { Text("Stop audio") }
            if (voice.partialTranscript.isNotBlank()) Text("Live transcript: ${voice.partialTranscript}")
            if (voice.pendingClip != null && idle)
                Column {
                    Text("Your recording is kept. Retry offline recognition or type its transcript below.",
                        color = MaterialTheme.colorScheme.secondary)
                    TextButton(onClick = onRetry) { Text("Retry saved transcript") }
                }
            TextButton(onClick = onSetupSpeech, enabled = idle) { Text("Offline speech setup") }
        }
        item {
            Text("Interview style", style = MaterialTheme.typography.titleMedium)
            GrillingPreset.entries.chunked(2).forEach { pair ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    pair.forEach { preset ->
                        FilterChip(selected = state.preset == preset, onClick = { onPreset(preset) },
                            enabled = sessionEditable && state.activeSessionId == null,
                            label = { Text(preset.name.lowercase().replaceFirstChar { it.uppercase() }) })
                    }
                }
            }
        }
        item {
            val session = state.vault.sessions.firstOrNull { it.id == state.activeSessionId }
            if (session == null) {
                OutlinedTextField(title, { title = it }, label = { Text("Session title") },
                    modifier = Modifier.fillMaxWidth(), singleLine = true, enabled = sessionEditable)
                TextButton(onClick = { onNewSession(title) }, enabled = sessionEditable && title.isNotBlank()) { Text("Start session") }
                if (state.vault.sessions.any { it.status == SessionStatus.TRANSCRIBED }) {
                    OutlinedButton(onClick = onDistill, enabled = sessionEditable) { Text("Distill latest ended session") }
                }
            } else {
                Text(session.title, style = MaterialTheme.typography.titleLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = onEndSession, enabled = sessionEditable) { Text("End session") }
                    Button(onClick = onDistill, enabled = sessionEditable && turns.isNotEmpty()) { Text("Distill to scene") }
                }
            }
        }
        item {
            OutlinedTextField(draft, onDraft, label = { Text("A memory, exactly as you remember it") },
                modifier = Modifier.fillMaxWidth(), minLines = 3,
                enabled = idle)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = onSubmit, enabled = idle && draft.isNotBlank()) { Text("Save turn") }
                OutlinedButton(onClick = onMic,
                    enabled = voice.recording || voice.orb == OrbState.SPEAKING ||
                        (idle && draft.isBlank() && voice.pendingClip == null)) {
                    Text(if (voice.recording) "Finish turn" else if (voice.orb == OrbState.SPEAKING) "Interrupt" else "Record memory")
                }
            }
            Text(if (voiceAvailable) "Pause to transcribe your saved clip offline. Tap the orb to barge in."
                else "Offline STT is unavailable. Record a clip, then type its transcript, or use text alone.",
                style = MaterialTheme.typography.bodySmall)
        }
        if (state.reply.isNotBlank()) item {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("ORB · VOICE & TEXT", style = MaterialTheme.typography.labelMedium,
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
                TextButton(onClick = onEcho, enabled = idle && state.vault.utterances.isNotEmpty()) { Text("Read aloud") }
            }
            Text("RAW reads original words; POLISHED reads the separate scene. Speech uses an offline TTS voice.",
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
