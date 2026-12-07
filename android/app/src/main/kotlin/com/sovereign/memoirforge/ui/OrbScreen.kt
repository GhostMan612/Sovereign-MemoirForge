// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.

package com.sovereign.memoirforge.ui

import android.media.AudioAttributes
import android.media.SoundPool
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.paint
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.sovereign.memoirforge.core.StudioState
import com.sovereign.memoirforge.data.GrillingPreset
import com.sovereign.memoirforge.data.SessionStatus
import com.sovereign.memoirforge.voice.OrbAudioCue
import com.sovereign.memoirforge.voice.OrbState
import com.sovereign.memoirforge.voice.VoiceOrbState
import java.util.Locale
import kotlinx.coroutines.flow.SharedFlow

@Composable
fun OrbScreen(
    state: StudioState, voice: VoiceOrbState, draft: String, voiceAvailable: Boolean,
    onDraft: (String) -> Unit, onSubmit: () -> Unit, onMic: () -> Unit,
    onOrbTap: () -> Unit, onStop: () -> Unit, onRetry: () -> Unit,
    onPreset: (GrillingPreset) -> Unit, onNewSession: (String) -> Unit, onEndSession: () -> Unit,
    onDistill: () -> Unit, onEcho: () -> Unit, audioCues: SharedFlow<OrbAudioCue>,
    onDiscardPendingClip: () -> Unit = {}, onDiscardDamagedClip: (String) -> Unit = {}
) {
    var title by rememberSaveable { mutableStateOf("") }
    var promptEra by rememberSaveable { mutableStateOf<String?>(null) }
    var promptSense by rememberSaveable { mutableStateOf<String?>(null) }
    var promptIndex by rememberSaveable { mutableIntStateOf(0) }
    val haptics = LocalHapticFeedback.current
    val context = LocalContext.current
    val soundPool = remember {
        SoundPool.Builder()
            .setMaxStreams(2)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ASSISTANT)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
            .build()
    }
    val listenSoundId = remember(soundPool) { soundPool.load(context, com.sovereign.memoirforge.R.raw.sfx_orb_listen_start, 1) }
    val probeSoundId = remember(soundPool) { soundPool.load(context, com.sovereign.memoirforge.R.raw.sfx_orb_probe_chime, 1) }
    val savedSoundId = remember(soundPool) { soundPool.load(context, com.sovereign.memoirforge.R.raw.sfx_scene_saved, 1) }
    // m-11: the pool is owned by OrbSoundEffects, which tracks async load
    // completion and only plays loaded samples (logging a warning on a 0
    // return) instead of silently dropping the first cue after composition.
    val soundEffects = remember(soundPool) {
        OrbSoundEffects(soundPool, mapOf(
            OrbAudioCue.MIC_LISTEN_START to listenSoundId,
            OrbAudioCue.SPOKEN_PROBE_START to probeSoundId,
            OrbAudioCue.SCENE_SAVED to savedSoundId
        ))
    }
    DisposableEffect(soundEffects) {
        onDispose { soundEffects.release() }
    }
    LaunchedEffect(voice.orb) {
        if (voice.orb in setOf(OrbState.LISTENING, OrbState.SPEAKING, OrbState.DISTILL))
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    }
    LaunchedEffect(audioCues) {
        audioCues.collect { cue ->
            runCatching { soundEffects.play(cue) }
        }
    }
    val idle = !state.loading && state.orb == OrbState.IDLE
    val sessionEditable = idle && voice.pendingClip == null
    val turns = state.vault.utterances.filter { it.sessionId == state.activeSessionId }
    val promptEras = remember(state.proustPrompts) { state.proustPrompts.map { it.eraTag }.distinct() }
    val promptSenses = remember(state.proustPrompts) { state.proustPrompts.map { it.sense }.distinct() }
    val prompts = state.proustPrompts.filter { prompt ->
        (promptEra == null || prompt.eraTag == promptEra) && (promptSense == null || prompt.sense == promptSense)
    }
    val currentPrompt = prompts.getOrNull(if (prompts.isEmpty()) 0 else promptIndex % prompts.size)
    LazyColumn(
        Modifier.fillMaxSize().paint(painterResource(com.sovereign.memoirforge.R.drawable.bg_tab_orb), contentScale = ContentScale.Crop),
        contentPadding = PaddingValues(20.dp),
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
        if (idle && currentPrompt != null) item(key = "proust-deck") {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Proust prompt deck", style = MaterialTheme.typography.titleMedium)
                    Text(currentPrompt.promptText)
                    Text("${currentPrompt.eraTag} · ${currentPrompt.sense}", style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.secondary)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        item(key = "prompt-era-all") {
                            FilterChip(promptEra == null, { promptEra = null; promptIndex = 0 },
                                label = { Text("All eras") })
                        }
                        items(promptEras, key = { "prompt-era-$it" }) { era ->
                            FilterChip(promptEra == era, { promptEra = era; promptIndex = 0 },
                                label = { Text(era) })
                        }
                    }
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        item(key = "prompt-sense-all") {
                            FilterChip(promptSense == null, { promptSense = null; promptIndex = 0 },
                                label = { Text("All senses") })
                        }
                        items(promptSenses, key = { "prompt-sense-$it" }) { sense ->
                            FilterChip(promptSense == sense, { promptSense = sense; promptIndex = 0 },
                                label = { Text(sense) })
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { promptIndex++ }) { Text("Another prompt") }
                        Button(onClick = { onDraft(currentPrompt.promptText) }) { Text("Use as starter") }
                    }
                }
            }
        }
        item {
            Text(voice.status, style = MaterialTheme.typography.bodySmall)
            if (voice.orb != OrbState.IDLE) OutlinedButton(onClick = onStop) { Text("Stop audio") }
            if (voice.partialTranscript.isNotBlank()) Text("Live transcript: ${voice.partialTranscript}")
            if (voice.pendingClip != null && idle)
                Column {
                    Text("Your recording is kept. Retry offline recognition or type its transcript below.",
                        color = MaterialTheme.colorScheme.secondary)
                    // BR-10: the queue behind the current clip, and the
                    // discard half of re-link-or-delete.
                    if (voice.pendingQueue.isNotEmpty())
                        Text("${voice.pendingQueue.size} more recovered clip(s) waiting after this one.",
                            style = MaterialTheme.typography.bodySmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = onRetry) { Text("Retry saved transcript") }
                        TextButton(onClick = onDiscardPendingClip) { Text("Discard clip") }
                    }
                }
            if (voice.damagedClips.isNotEmpty() && idle)
                Column {
                    Text("Damaged clip(s) that cannot be transcribed — delete them or leave them in the vault:",
                        color = MaterialTheme.colorScheme.secondary)
                    voice.damagedClips.forEach { damaged ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("${damaged.audioPath.substringAfterLast("/")} — ${damaged.reason}",
                                Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                            TextButton(onClick = { onDiscardDamagedClip(damaged.audioPath) }) { Text("Delete") }
                        }
                    }
                }
        }
        item {
            Text("Interview style", style = MaterialTheme.typography.titleMedium)
            GrillingPreset.entries.chunked(2).forEach { pair ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    pair.forEach { preset ->
                        FilterChip(selected = state.preset == preset, onClick = { onPreset(preset) },
                            enabled = sessionEditable && state.activeSessionId == null,
                            leadingIcon = {
                                Icon(
                                    painterResource(
                                        when (preset) {
                                            GrillingPreset.PORCH -> com.sovereign.memoirforge.R.drawable.ic_preset_porch
                                            GrillingPreset.INVESTIGATIVE -> com.sovereign.memoirforge.R.drawable.ic_preset_investigative
                                            GrillingPreset.SENSORY -> com.sovereign.memoirforge.R.drawable.ic_preset_sensory
                                            GrillingPreset.CHRONOLOGICAL -> com.sovereign.memoirforge.R.drawable.ic_preset_chronological
                                        }
                                    ),
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                            },
                            label = { Text(preset.name.lowercase(Locale.ROOT).replaceFirstChar { it.uppercase(Locale.ROOT) }) })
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
            TextButton(onClick = onEcho, enabled = idle && state.vault.utterances.isNotEmpty()) {
                Text("Read aloud · ${state.echoMode.name}")
            }
            Text("Readback mode and voice tuning live in Settings.",
                style = MaterialTheme.typography.bodySmall)
        }
        if (state.crutches.isNotEmpty()) item {
            Text("Craft notes · suggestions, not rewrites", style = MaterialTheme.typography.titleMedium)
            state.crutches.forEach { Text("${it.phrase}: ${it.coachingTip}", style = MaterialTheme.typography.bodySmall) }
        }
        item { Text("Live transcript · immutable sources", style = MaterialTheme.typography.titleMedium) }
        if (turns.isEmpty()) item { Text("Start with a place you can still picture.") }
        items(turns, key = { it.id }) { utterance ->
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp)) {
                    Text("${utterance.speaker} · turn #${utterance.id}", style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.secondary)
                    Text(utterance.verbatimText)
                }
            }
        }
    }
}
