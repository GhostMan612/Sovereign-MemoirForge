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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.paint
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.sovereign.memoirforge.core.StudioState
import com.sovereign.memoirforge.data.EntityType
import com.sovereign.memoirforge.data.OpenLoop
import com.sovereign.memoirforge.data.Session
import com.sovereign.memoirforge.data.Scene
import com.sovereign.memoirforge.data.Speaker
import com.sovereign.memoirforge.data.Utterance

@Composable
fun VaultScreen(
    state: StudioState,
    onEntity: (EntityType, String, String) -> Unit,
    onScene: (Long, String, String) -> Unit,
    onResolve: (Long, Long) -> Unit,
    playingPath: String? = null,
    onPlay: (String) -> Unit = {},
    onRenameSession: (Long, String) -> Unit,
    onDeleteOpenLoop: (Long) -> Unit,
    onDeleteUtterance: (Long) -> Unit,
    onDeleteSession: (Long) -> Unit,
    onSearchScenes: (String) -> Unit,
    onSearchLexemes: (String) -> Unit
) {
    var name by rememberSaveable { mutableStateOf("") }
    var pseudonym by rememberSaveable { mutableStateOf("") }
    var type by rememberSaveable { mutableStateOf(EntityType.PERSON) }
    var editing by remember { mutableStateOf<Scene?>(null) }
    var renamingSession by remember { mutableStateOf<Session?>(null) }
    var confirmDeleteLoop by remember { mutableStateOf<OpenLoop?>(null) }
    var confirmDeleteUtterance by remember { mutableStateOf<Utterance?>(null) }
    var confirmDeleteSession by remember { mutableStateOf<Session?>(null) }
    var query by rememberSaveable { mutableStateOf("") }
    LazyColumn(Modifier.fillMaxSize().paint(painterResource(com.sovereign.memoirforge.R.drawable.bg_tab_vault), contentScale = ContentScale.Crop),
        contentPadding = PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Text("The private vault", style = MaterialTheme.typography.headlineMedium)
            Text("Original words stay untouched. Draft scenes are yours to revise.")
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(query, {
                    query = it
                    onSearchScenes(it)
                    onSearchLexemes(it)
                }, label = { Text("Search scenes and lexicon") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                state.sceneSearchResults.forEach { scene ->
                    TextButton(onClick = { editing = scene }) { Text("Scene: ${scene.title}") }
                }
                state.lexemeSearchResults.forEach { lexeme ->
                    Text("${lexeme.word} (${lexeme.pos}) ? ${lexeme.definition}", style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        item { Text("Sessions & original turns", style = MaterialTheme.typography.titleLarge) }
        if (state.vault.sessions.isEmpty()) item { Text("No sessions yet. Capture your first memory on the Orb tab.") }
        state.vault.sessions.forEach { session ->
            item(key = "session-${session.id}") {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("${session.title} · ${session.status}", Modifier.weight(1f),
                        style = MaterialTheme.typography.titleMedium)
                    TextButton(onClick = { renamingSession = session }) { Text("Rename") }
                    TextButton(onClick = { confirmDeleteSession = session }) { Text("Delete session") }
                }
            }
            items(state.vault.utterances.filter { it.sessionId == session.id }, key = { "turn-${it.id}" }) { utterance ->
                Column {
                    Text("#${utterance.id} · ${utterance.speaker} · ${utterance.confidence}\n${utterance.verbatimText}")
                    utterance.audioPath?.let { path ->
                        TextButton(onClick = { onPlay(path) }) {
                            Text(if (playingPath == path) "Stop original audio" else "Play original audio · ${utterance.endMs - utterance.startMs} ms")
                        }
                    }
                    TextButton(onClick = { confirmDeleteUtterance = utterance }) { Text("Delete turn") }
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
                    TextButton(onClick = { confirmDeleteLoop = loop }) { Text("Delete loop") }
                    if (latest == null) {
                    }
                }
            }
        }
    }
    editing?.let { scene ->
        var title by remember(scene.id) { mutableStateOf(scene.title) }
        var body by remember(scene.id) { mutableStateOf(scene.polishedMd) }
        var awaitingSave by remember(scene.id) { mutableStateOf(false) }
        var inlineError by remember(scene.id) { mutableStateOf<String?>(null) }
        var pendingTitle by remember(scene.id) { mutableStateOf("") }
        var pendingBody by remember(scene.id) { mutableStateOf("") }
        LaunchedEffect(state.error) {
            if (awaitingSave && state.error != null) { inlineError = state.error; awaitingSave = false }
        }
        LaunchedEffect(state.vault.scenes) {
            val saved = state.vault.scenes.firstOrNull { it.id == scene.id }
            if (awaitingSave && saved != null && saved.title == pendingTitle && saved.polishedMd == pendingBody) {
                editing = null
            }
        }
        AlertDialog(onDismissRequest = { editing = null }, title = { Text("Edit scene") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(title, { title = it }, label = { Text("Title") })
                    OutlinedTextField(body, { body = it }, label = { Text("Scene prose") }, minLines = 4, maxLines = 12)
                    inlineError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    pendingTitle = title; pendingBody = body
                    inlineError = null
                    awaitingSave = true
                    onScene(scene.id, title, body)
                },
                    enabled = title.isNotBlank() && body.isNotBlank()) { Text("Save scene") }
            },
            dismissButton = { TextButton(onClick = { editing = null }) { Text("Cancel") } })
    }
    renamingSession?.let { session ->
        var newTitle by remember(session.id) { mutableStateOf(session.title) }
        var awaitingRename by remember(session.id) { mutableStateOf(false) }
        var renameError by remember(session.id) { mutableStateOf<String?>(null) }
        LaunchedEffect(state.error) {
            if (awaitingRename && state.error != null) { renameError = state.error; awaitingRename = false }
        }
        LaunchedEffect(state.vault.sessions) {
            val saved = state.vault.sessions.firstOrNull { it.id == session.id }
            if (awaitingRename && saved != null && saved.title == newTitle) renamingSession = null
        }
        AlertDialog(onDismissRequest = { renamingSession = null }, title = { Text("Rename session") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(newTitle, { newTitle = it }, label = { Text("Session title") })
                    renameError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    renameError = null
                    awaitingRename = true
                    onRenameSession(session.id, newTitle)
                }, enabled = newTitle.isNotBlank()) { Text("Save name") }
            },
            dismissButton = { TextButton(onClick = { renamingSession = null }) { Text("Cancel") } })
    }
    confirmDeleteLoop?.let { loop ->
        AlertDialog(onDismissRequest = { confirmDeleteLoop = null }, title = { Text("Delete open loop?") },
            text = { Text(loop.question) },
            confirmButton = {
                TextButton(onClick = { onDeleteOpenLoop(loop.id); confirmDeleteLoop = null }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { confirmDeleteLoop = null }) { Text("Cancel") } })
    }
    confirmDeleteUtterance?.let { utterance ->
        AlertDialog(onDismissRequest = { confirmDeleteUtterance = null }, title = { Text("Delete this turn?") },
            text = {
                Text(utterance.verbatimText.take(200) +
                    if (utterance.audioPath != null) "\n\nThe recorded audio for this turn is deleted too." else "")
            },
            confirmButton = {
                TextButton(onClick = { onDeleteUtterance(utterance.id); confirmDeleteUtterance = null }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { confirmDeleteUtterance = null }) { Text("Cancel") } })
    }
    confirmDeleteSession?.let { session ->
        AlertDialog(onDismissRequest = { confirmDeleteSession = null }, title = { Text("Delete session?") },
            text = {
                Text("“${session.title}” and every turn in it are deleted, including the recorded audio. " +
                    "Distilled scenes are kept.")
            },
            confirmButton = {
                TextButton(onClick = { onDeleteSession(session.id); confirmDeleteSession = null }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { confirmDeleteSession = null }) { Text("Cancel") } })
    }
}
