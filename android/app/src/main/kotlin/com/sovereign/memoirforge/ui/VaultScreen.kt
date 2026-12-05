// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.

package com.sovereign.memoirforge.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.paint
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.sovereign.memoirforge.core.StudioState
import com.sovereign.memoirforge.data.EntityType
import com.sovereign.memoirforge.data.Scene
import com.sovereign.memoirforge.data.Speaker

@Composable
fun VaultScreen(
    state: StudioState,
    onEntity: (EntityType, String, String) -> Unit,
    onScene: (Long, String, String) -> Unit,
    onResolve: (Long, Long) -> Unit,
    playingPath: String? = null,
    onPlay: (String) -> Unit = {}
) {
    var name by rememberSaveable { mutableStateOf("") }
    var pseudonym by rememberSaveable { mutableStateOf("") }
    var type by rememberSaveable { mutableStateOf(EntityType.PERSON) }
    var editing by remember { mutableStateOf<Scene?>(null) }
    LazyColumn(Modifier.fillMaxSize().paint(painterResource(com.sovereign.memoirforge.R.drawable.bg_tab_vault), contentScale = ContentScale.Crop),
        contentPadding = PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Text("The private vault", style = MaterialTheme.typography.headlineMedium)
            Text("Original words stay untouched. Draft scenes are yours to revise.")
        }
        item { Text("Sessions & original turns", style = MaterialTheme.typography.titleLarge) }
        if (state.vault.sessions.isEmpty()) item { Text("No sessions yet. Capture your first memory on the Orb tab.") }
        state.vault.sessions.forEach { session ->
            item(key = "session-${session.id}") {
                Text("${session.title} · ${session.status}", style = MaterialTheme.typography.titleMedium)
            }
            items(state.vault.utterances.filter { it.sessionId == session.id }, key = { "turn-${it.id}" }) { utterance ->
                Column {
                    Text("#${utterance.id} · ${utterance.speaker} · ${utterance.confidence}\n${utterance.verbatimText}")
                    utterance.audioPath?.let { path ->
                        TextButton(onClick = { onPlay(path) }) {
                            Text(if (playingPath == path) "Stop original audio" else "Play original audio · ${utterance.endMs - utterance.startMs} ms")
                        }
                    }
                }
            }
        }
        item { Text("Chapters & scenes", style = MaterialTheme.typography.titleLarge) }
        items(state.vault.chapters, key = { "chapter-${it.id}" }) {
            Text("${it.orderIndex + 1}. ${it.title} ${it.eraLabel}", style = MaterialTheme.typography.titleMedium)
        }
        if (state.vault.scenes.isEmpty()) item { Text("Distill a captured session to create a source-linked scene.") }
        items(state.vault.scenes, key = { "scene-${it.id}" }) { scene ->
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp)) {
                    Text(scene.title, style = MaterialTheme.typography.titleMedium)
                    Text(scene.polishedMd)
                    Text("Sources: ${scene.sourceUtteranceIds.joinToString { "#$it" }}",
                        style = MaterialTheme.typography.bodySmall)
                    TextButton(onClick = { editing = scene }) { Text("Edit scene, not originals") }
                }
            }
        }
        item {
            Text("Cast & pseudonyms", style = MaterialTheme.typography.titleLarge)
            Text("Add a person, place, or uniquely named event. Exact names in future turns can anchor timeline checks.",
                style = MaterialTheme.typography.bodySmall)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                EntityType.entries.forEach { kind ->
                    FilterChip(type == kind, { type = kind }, label = { Text(kind.name) })
                }
            }
            OutlinedTextField(name, { name = it }, label = { Text("Real name / event name") }, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(pseudonym, { pseudonym = it }, label = { Text("Pseudonym (optional)") }, modifier = Modifier.fillMaxWidth())
            Button(onClick = { onEntity(type, name, pseudonym) }, enabled = !state.loading && name.isNotBlank()) {
                Text("Save cast entry")
            }
        }
        items(state.vault.entities, key = { "entity-${it.id}" }) {
            Text("${it.type} · ${it.realName}" + if (it.pseudonym.isBlank()) "" else " → ${it.pseudonym}")
        }
        item { Text("Unresolved threads", style = MaterialTheme.typography.titleLarge) }
        if (state.vault.openLoops.isEmpty()) item { Text("No unresolved questions.") }
        items(state.vault.openLoops, key = { "loop-${it.id}" }) { loop ->
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp)) {
                    Text(loop.question)
                    Text("Priority ${loop.priority} · ${loop.topicTag}", style = MaterialTheme.typography.bodySmall)
                    val latest = state.vault.utterances.lastOrNull { it.speaker == Speaker.USER }
                    if (latest != null) {
                        Text("Latest source #${latest.id}: ${latest.verbatimText.take(120)}",
                            style = MaterialTheme.typography.bodySmall)
                        TextButton(onClick = { onResolve(loop.id, latest.id) }) { Text("Resolve with source #${latest.id}") }
                    }
                }
            }
        }
    }
    editing?.let { scene ->
        var title by remember(scene.id) { mutableStateOf(scene.title) }
        var body by remember(scene.id) { mutableStateOf(scene.polishedMd) }
        AlertDialog(onDismissRequest = { editing = null }, title = { Text("Edit scene") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(title, { title = it }, label = { Text("Title") })
                    OutlinedTextField(body, { body = it }, label = { Text("Scene prose") }, minLines = 4, maxLines = 12)
                }
            },
            confirmButton = {
                TextButton(onClick = { onScene(scene.id, title, body); editing = null },
                    enabled = title.isNotBlank() && body.isNotBlank()) { Text("Save scene") }
            },
            dismissButton = { TextButton(onClick = { editing = null }) { Text("Cancel") } })
    }
}
