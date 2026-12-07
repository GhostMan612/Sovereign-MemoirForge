// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.

package com.sovereign.memoirforge.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.paint
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.sovereign.memoirforge.core.StudioState
import com.sovereign.memoirforge.data.Chapter
import com.sovereign.memoirforge.data.Entity
import com.sovereign.memoirforge.data.EntityMentionView
import com.sovereign.memoirforge.data.MemoirExportRequest
import com.sovereign.memoirforge.data.OpenLoop
import com.sovereign.memoirforge.data.Scene
import com.sovereign.memoirforge.data.Speaker
import com.sovereign.memoirforge.editor.GapRadarBuilder
import com.sovereign.memoirforge.editor.ProseCoachAnalyzer
import java.util.Locale

@Composable
fun ManuscriptScreen(
    state: StudioState,
    playingPath: String? = null,
    onPlay: (String) -> Unit = {},
    onCreateChapter: (String, String, String) -> Unit,
    onMoveChapter: (Long, Int) -> Unit,
    onUpdateChapter: (Chapter) -> Unit,
    onCreateScene: (String, String, List<Long>, Long?, Int?, Int?) -> Unit,
    onSaveScene: (Scene) -> Unit,
    onUpdateEntity: (Entity) -> Unit,
    onGrill: (String) -> Unit,
    onExport: (MemoirExportRequest) -> Unit,
    onDeleteChapter: (Long) -> Unit,
    onDeleteScene: (Long) -> Unit,
    onDeleteEntity: (Long) -> Unit,
    onDeleteOpenLoop: (Long) -> Unit,
    onSearchScenes: (String) -> Unit
) {
    var section by rememberSaveable { mutableStateOf("Chapters") }
    var editingSceneId by remember { mutableStateOf<Long?>(null) }
    var editingChapterId by remember { mutableStateOf<Long?>(null) }
    var editingEntityId by remember { mutableStateOf<Long?>(null) }
    var creatingScene by remember { mutableStateOf(false) }
    var confirmDeleteChapter by remember { mutableStateOf<Chapter?>(null) }
    var confirmDeleteScene by remember { mutableStateOf<Scene?>(null) }
    var confirmDeleteEntity by remember { mutableStateOf<Entity?>(null) }
    var confirmDeleteLoop by remember { mutableStateOf<OpenLoop?>(null) }
    var sceneQuery by rememberSaveable { mutableStateOf("") }
    var chapterSaveAwaiting by remember { mutableStateOf(false) }
    var chapterSaveError by remember { mutableStateOf<String?>(null) }
    var pendingChapterTitle by remember { mutableStateOf("") }
    var highlightedUtteranceId by remember { mutableStateOf<Long?>(null) }
    var chapterTitle by rememberSaveable { mutableStateOf("") }
    var chapterEra by rememberSaveable { mutableStateOf("") }
    var chapterSummary by rememberSaveable { mutableStateOf("") }
    var exportTitle by rememberSaveable { mutableStateOf("") }
    var exportChapterId by remember { mutableStateOf<Long?>(null) }
    var usePseudonyms by rememberSaveable { mutableStateOf(false) }
    var includeAppendix by rememberSaveable { mutableStateOf(false) }
    var includeMetadata by rememberSaveable { mutableStateOf(true) }
    var includeOpenLoops by rememberSaveable { mutableStateOf(false) }
    val listState = rememberLazyListState()
    val radar = remember(state.vault) { GapRadarBuilder.build(state.vault) }
    val chapters = state.vault.chapters.sortedWith(compareBy<Chapter> { it.orderIndex }.thenBy { it.id })
    val scenesByChapter = state.vault.scenes.groupBy { it.chapterId }
    val utterancesById = state.vault.utterances.associateBy { it.id }
    val userUtterances = state.vault.utterances.filter { it.speaker == Speaker.USER }
    val mentionCounts = state.vault.mentions.groupingBy { it.entityId }.eachCount()
    val highlightedUtterance = highlightedUtteranceId?.let { utterancesById[it] }
    LaunchedEffect(highlightedUtteranceId, section) {
        if (highlightedUtteranceId != null && section == "Chapters") listState.animateScrollToItem(0)
    }
    LaunchedEffect(state.error) {
        if (chapterSaveAwaiting && state.error != null) {
            chapterSaveError = state.error
            chapterSaveAwaiting = false
        }
    }
    LaunchedEffect(state.vault.chapters) {
        if (chapterSaveAwaiting && state.vault.chapters.any { it.title == pendingChapterTitle }) {
            chapterTitle = ""; chapterEra = ""; chapterSummary = ""
            chapterSaveAwaiting = false
        }
    }
    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize().paint(painterResource(com.sovereign.memoirforge.R.drawable.bg_tab_manuscript), contentScale = ContentScale.Crop),
        contentPadding = PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text("Manuscript workbench", style = MaterialTheme.typography.headlineMedium)
            Text("Shape polished scenes without changing the words you first spoke.")
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("Chapters", "Cast", "Radar", "Export").forEach { target ->
                    FilterChip(section == target, { section = target }, label = { Text(target) })
                }
            }
        }
        if (highlightedUtterance != null && section == "Chapters") item(key = "jumped-source") {
            Card(
                Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
            ) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Jumped source #${highlightedUtterance.id} · ${highlightedUtterance.speaker} · ${highlightedUtterance.confidence}",
                        style = MaterialTheme.typography.titleSmall)
                    Text(highlightedUtterance.verbatimText)
                    highlightedUtterance.audioPath?.let { path ->
                        TextButton(onClick = { onPlay(path) }) {
                            Text(if (playingPath == path) "Stop original audio" else "Play original audio")
                        }
                    }
                }
            }
        }
        when (section) {
            "Chapters" -> {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedTextField(sceneQuery, { sceneQuery = it; onSearchScenes(it) },
                            label = { Text("Search scenes") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                        state.sceneSearchResults.forEach { scene ->
                            TextButton(onClick = { editingSceneId = scene.id }) { Text("Scene: ${scene.title}") }
                        }
                    }
                }
                item {
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("New chapter", style = MaterialTheme.typography.titleMedium)
                            OutlinedTextField(chapterTitle, { chapterTitle = it }, label = { Text("Chapter title") },
                                modifier = Modifier.fillMaxWidth(), singleLine = true)
                            OutlinedTextField(chapterEra, { chapterEra = it }, label = { Text("Era label (optional)") },
                                modifier = Modifier.fillMaxWidth(), singleLine = true)
                            OutlinedTextField(chapterSummary, { chapterSummary = it },
                                label = { Text("Chapter summary (optional)") },
                                modifier = Modifier.fillMaxWidth(), minLines = 2, maxLines = 6)
                            Button(
                                onClick = {
                                    pendingChapterTitle = chapterTitle.trim()
                                    chapterSaveError = null
                                    chapterSaveAwaiting = true
                                    onCreateChapter(chapterTitle, chapterEra, chapterSummary)
                                },
                                enabled = !state.loading && chapterTitle.isNotBlank()
                            ) { Text("Add chapter") }
                            chapterSaveError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                        }
                    }
                }
                if (chapters.isEmpty() && state.vault.scenes.isEmpty()) item {
                    Text("No chapters or scenes yet. Distill a session on the Orb, or add a chapter to begin shaping the book.")
                }
                itemsIndexed(chapters, key = { _, chapter -> "chapter-${chapter.id}" }) { index, chapter ->
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("${index + 1}. ${chapter.title}", Modifier.weight(1f),
                                    style = MaterialTheme.typography.titleLarge)
                                TextButton(onClick = { onMoveChapter(chapter.id, -1) },
                                    enabled = index > 0) { Text("Move up") }
                                TextButton(onClick = { onMoveChapter(chapter.id, 1) },
                                    enabled = index < chapters.lastIndex) { Text("Move down") }
                                TextButton(onClick = { editingChapterId = chapter.id }) { Text("Edit") }
                                TextButton(onClick = { confirmDeleteChapter = chapter }) { Text("Delete") }
                            }
                            if (chapter.eraLabel.isNotBlank()) Text(chapter.eraLabel,
                                color = MaterialTheme.colorScheme.secondary)
                            if (chapter.summaryMd.isNotBlank()) Text(chapter.summaryMd)
                            val scenes = scenesByChapter[chapter.id].orEmpty()
                            if (scenes.isEmpty()) Text("No scenes in this chapter yet.")
                            scenes.forEach { scene -> SceneBlock(scene, utterancesById, highlightedUtteranceId, playingPath, onPlay, onDelete = { confirmDeleteScene = scene }) { editingSceneId = scene.id } }
                        }
                    }
                }
                val unbound = scenesByChapter[null].orEmpty()
                if (unbound.isNotEmpty()) {
                    item { Text("Unbound scenes", style = MaterialTheme.typography.titleLarge) }
                    items(unbound, key = { "scene-${it.id}" }) { scene ->
                        Card(Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(14.dp)) {
                                SceneBlock(scene, utterancesById, highlightedUtteranceId, playingPath, onPlay, onDelete = { confirmDeleteScene = scene }) { editingSceneId = scene.id }
                            }
                        }
                    }
                }
                item {
                    Button(onClick = { creatingScene = true }, enabled = !state.loading && userUtterances.isNotEmpty()) {
                        Text("Create scene from sources")
                    }
                    if (userUtterances.isEmpty()) Text("Capture a memory on the Orb before creating a scene.")
                }
            }
            "Cast" -> {
                item {
                    Text("Cast & places dossier", style = MaterialTheme.typography.titleLarge)
                    Text("The real name stays in the private vault. A pseudonym is used only by your choice, including in exports.",
                        style = MaterialTheme.typography.bodySmall)
                }
                if (state.vault.entities.isEmpty()) item {
                    Text("No cast entries yet. Add people, places, or named events in the Vault.")
                }
                items(state.vault.entities.sortedWith(compareBy<Entity> { it.type.ordinal }.thenBy { it.realName.lowercase(Locale.ROOT) }),
                    key = { "cast-${it.id}" }) { entity ->
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("${entity.type} · ${entity.realName}", style = MaterialTheme.typography.titleMedium)
                            Text(if (entity.pseudonym.isBlank()) "Pseudonym: not set" else "Pseudonym: ${entity.pseudonym}")
                            Text(if (entity.relationship.isBlank()) "Relationship: not noted" else "Relationship: ${entity.relationship}")
                            Text("Mentions: ${mentionCounts[entity.id] ?: 0}",
                                color = MaterialTheme.colorScheme.secondary)
                            if (entity.notesMd.isNotBlank()) Text(entity.notesMd)
                            TextButton(onClick = { editingEntityId = entity.id }) { Text("Edit dossier") }
                            TextButton(onClick = { confirmDeleteEntity = entity }) { Text("Delete") }
                            state.vault.mentions.filter { it.entityId == entity.id }.take(4).forEach { mention ->
                                Text("#${mention.utteranceId} · ${mention.mentionedYear?.let { "year $it" } ?: "year unknown"} · " +
                                    (mention.mentionedAge?.let { "age $it" } ?: "age unknown") + "\n" +
                                    mention.utteranceText.take(160), style = MaterialTheme.typography.bodySmall)
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    TextButton(onClick = {
                                        highlightedUtteranceId = mention.utteranceId
                                        section = "Chapters"
                                    }) { Text("Jump to utterance") }
                                    mention.utteranceAudioPath?.let { path ->
                                        TextButton(onClick = { onPlay(path) }) {
                                            Text(if (playingPath == path) "Stop audio" else "Play audio")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            "Radar" -> {
                item {
                    Text("Contradiction & open-loop radar", style = MaterialTheme.typography.titleLarge)
                    Text("Conflicts are surfaced from saved mentions. Nothing is rewritten for you.")
                }
                item { Text("Timeline contradictions", style = MaterialTheme.typography.titleMedium) }
                if (radar.conflicts.isEmpty()) item { Text("No timeline contradictions found in the saved mentions.") }
                items(radar.conflicts, key = { "conflict-${it.entityId}-${it.first.utteranceId}-${it.second.utteranceId}" }) { conflict ->
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("${conflict.entityName} · ${conflict.entityType}", style = MaterialTheme.typography.titleMedium)
                            Text(conflict.explanation)
                            MentionBlock(conflict.first, playingPath, onPlay) {
                                highlightedUtteranceId = it
                                section = "Chapters"
                            }
                            MentionBlock(conflict.second, playingPath, onPlay) {
                                highlightedUtteranceId = it
                                section = "Chapters"
                            }
                        }
                    }
                }
                item { Text("Unresolved open loops", style = MaterialTheme.typography.titleMedium) }
                if (radar.loops.isEmpty()) item { Text("No unresolved questions. The Orb will surface new ones as you remember.") }
                items(radar.loops, key = { "radar-loop-${it.id}" }) { loop ->
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(loop.question)
                            Text("Priority ${loop.priority} · ${loop.topicTag}", style = MaterialTheme.typography.bodySmall)
                            Button(onClick = { onGrill(loop.question) }) { Text("Grill Me On This") }
                            TextButton(onClick = { confirmDeleteLoop = loop }) { Text("Delete loop") }
                        }
                    }
                }
            }
            else -> {
                item {
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Export manuscript", style = MaterialTheme.typography.titleLarge)
                            Text("Choose a destination with Android's file picker. Exporting never changes memoir.db.",
                                style = MaterialTheme.typography.bodySmall)
                            OutlinedTextField(exportTitle, { exportTitle = it }, label = { Text("Export title (optional)") },
                                modifier = Modifier.fillMaxWidth(), singleLine = true)
                            Text("Scope", style = MaterialTheme.typography.titleMedium)
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                item {
                                    FilterChip(exportChapterId == null, { exportChapterId = null },
                                        label = { Text("Full memoir") })
                                }
                                items(chapters, key = { "export-${it.id}" }) { chapter ->
                                    FilterChip(exportChapterId == chapter.id, { exportChapterId = chapter.id },
                                        label = { Text(chapter.title) })
                                }
                            }
                            ExportToggle("Use pseudonyms", usePseudonyms) { usePseudonyms = it }
                            ExportToggle("Include verbatim appendix", includeAppendix) { includeAppendix = it }
                            // BR-06: the toggle's consequence, in plain words — the
                            // appendix default itself stays off (Glenn's call).
                            Text("Without the appendix, the original dictated wording is not included in the export.",
                                style = MaterialTheme.typography.bodySmall)
                            ExportToggle("Include metadata footer", includeMetadata) { includeMetadata = it }
                            ExportToggle("Include open questions appendix", includeOpenLoops) { includeOpenLoops = it }
                            Button(
                                onClick = {
                                    onExport(MemoirExportRequest(exportTitle.trim(), exportChapterId,
                                        usePseudonyms, includeAppendix, includeMetadata, includeOpenLoops))
                                },
                                enabled = !state.loading
                            ) { Text("Choose file and export Markdown") }
                            Text(if (usePseudonyms) "Real names will be replaced in titles, scenes, and the optional appendix." +
                                " Longest names are replaced first."
                                else "The export will use the real names stored in the private vault.",
                                style = MaterialTheme.typography.bodySmall)
                            // BR-19: the loss contract, on the card itself — a
                            // Markdown file is not a backup, and uninstalling
                            // deletes the vault with no cloud copy to fall back on.
                            Text("This Markdown file is not a backup: it holds no audio, no cast or mention data, " +
                                "and no open questions unless their appendices are on. Uninstalling MemoirForge " +
                                "permanently deletes your private vault — there is no cloud backup.",
                                style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }
    }

    val editingChapter = editingChapterId?.let { id -> chapters.firstOrNull { it.id == id } }
    if (editingChapter != null) {
        var title by remember(editingChapter.id) { mutableStateOf(editingChapter.title) }
        var era by remember(editingChapter.id) { mutableStateOf(editingChapter.eraLabel) }
        var summary by remember(editingChapter.id) { mutableStateOf(editingChapter.summaryMd) }
        var awaitingSave by remember(editingChapter.id) { mutableStateOf(false) }
        var inlineError by remember(editingChapter.id) { mutableStateOf<String?>(null) }
        LaunchedEffect(state.error) {
            if (awaitingSave && state.error != null) { inlineError = state.error; awaitingSave = false }
        }
        LaunchedEffect(state.vault.chapters) {
            val saved = state.vault.chapters.firstOrNull { it.id == editingChapter.id }
            if (awaitingSave && saved != null && saved.title == title && saved.eraLabel == era &&
                saved.summaryMd == summary) editingChapterId = null
        }
        AlertDialog(
            onDismissRequest = { editingChapterId = null },
            title = { Text("Edit chapter") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(title, { title = it }, label = { Text("Chapter title") })
                    OutlinedTextField(era, { era = it }, label = { Text("Era label") })
                    OutlinedTextField(summary, { summary = it }, label = { Text("Chapter summary") },
                        minLines = 3, maxLines = 8)
                    inlineError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        inlineError = null
                        awaitingSave = true
                        onUpdateChapter(editingChapter.copy(title = title, eraLabel = era, summaryMd = summary))
                    },
                    enabled = title.isNotBlank()
                ) { Text("Save chapter") }
            },
            dismissButton = { TextButton(onClick = { editingChapterId = null }) { Text("Cancel") } }
        )
    }

    val editingEntity = editingEntityId?.let { id -> state.vault.entities.firstOrNull { it.id == id } }
    if (editingEntity != null) {
        var pseudonym by remember(editingEntity.id) { mutableStateOf(editingEntity.pseudonym) }
        var relationship by remember(editingEntity.id) { mutableStateOf(editingEntity.relationship) }
        var notes by remember(editingEntity.id) { mutableStateOf(editingEntity.notesMd) }
        var awaitingSave by remember(editingEntity.id) { mutableStateOf(false) }
        var inlineError by remember(editingEntity.id) { mutableStateOf<String?>(null) }
        LaunchedEffect(state.error) {
            if (awaitingSave && state.error != null) { inlineError = state.error; awaitingSave = false }
        }
        LaunchedEffect(state.vault.entities) {
            val saved = state.vault.entities.firstOrNull { it.id == editingEntity.id }
            if (awaitingSave && saved != null && saved.pseudonym == pseudonym &&
                saved.relationship == relationship && saved.notesMd == notes) editingEntityId = null
        }
        AlertDialog(
            onDismissRequest = { editingEntityId = null },
            title = { Text("Cast dossier") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("${editingEntity.type} · ${editingEntity.realName}")
                    OutlinedTextField(pseudonym, { pseudonym = it }, label = { Text("Pseudonym (blank keeps real name in exports)") })
                    OutlinedTextField(relationship, { relationship = it }, label = { Text("Relationship") })
                    OutlinedTextField(notes, { notes = it }, label = { Text("Notes") }, minLines = 3, maxLines = 8)
                    inlineError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    inlineError = null
                    awaitingSave = true
                    onUpdateEntity(editingEntity.copy(pseudonym = pseudonym, relationship = relationship, notesMd = notes))
                }) { Text("Save dossier") }
            },
            dismissButton = { TextButton(onClick = { editingEntityId = null }) { Text("Cancel") } }
        )
    }

    if (creatingScene) {
        var title by remember { mutableStateOf("") }
        var body by remember { mutableStateOf("") }
        var chapterId by remember { mutableStateOf<Long?>(null) }
        var yearStart by remember { mutableStateOf("") }
        var yearEnd by remember { mutableStateOf("") }
        var selectedSources by remember { mutableStateOf<Set<Long>>(emptySet()) }
        var awaitingSave by remember { mutableStateOf(false) }
        var inlineError by remember { mutableStateOf<String?>(null) }
        var pendingTitle by remember { mutableStateOf("") }
        var pendingBody by remember { mutableStateOf("") }
        LaunchedEffect(state.error) {
            if (awaitingSave && state.error != null) { inlineError = state.error; awaitingSave = false }
        }
        LaunchedEffect(state.vault.scenes) {
            if (awaitingSave && state.vault.scenes.any { it.title == pendingTitle && it.polishedMd == pendingBody }) {
                creatingScene = false
            }
        }
        val startYear = yearStart.toIntOrNull()
        val endYear = yearEnd.toIntOrNull()
        val yearsValid = (yearStart.isBlank() || startYear != null) && (yearEnd.isBlank() || endYear != null) &&
            (startYear == null || endYear == null || endYear >= startYear)
        AlertDialog(
            onDismissRequest = { creatingScene = false },
            title = { Text("Create polished scene") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()).heightIn(max = 560.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(title, { title = it }, label = { Text("Scene title") },
                        modifier = Modifier.fillMaxWidth())
                    ChapterSelector(chapters, chapterId) { chapterId = it }
                    OutlinedTextField(body, { body = it }, label = { Text("Polished scene") },
                        modifier = Modifier.fillMaxWidth(), minLines = 5, maxLines = 12)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(yearStart, { yearStart = it.filter(Char::isDigit) },
                            label = { Text("Era year start") }, modifier = Modifier.weight(1f), singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                        OutlinedTextField(yearEnd, { yearEnd = it.filter(Char::isDigit) },
                            label = { Text("Era year end") }, modifier = Modifier.weight(1f), singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                    }
                    if (!yearsValid) Text("Era years must be valid and in order.", color = MaterialTheme.colorScheme.error)
                    inlineError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                    Text("Link immutable sources", style = MaterialTheme.typography.titleSmall)
                    if (userUtterances.isEmpty()) Text("No user utterances are available yet.")
                    userUtterances.forEach { utterance ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(
                                checked = utterance.id in selectedSources,
                                onCheckedChange = { checked ->
                                    selectedSources = if (checked) selectedSources + utterance.id else selectedSources - utterance.id
                                }
                            )
                            Text("#${utterance.id} · ${utterance.verbatimText.take(140)}",
                                Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingTitle = title; pendingBody = body
                        inlineError = null
                        awaitingSave = true
                        onCreateScene(title, body, selectedSources.sorted(), chapterId, startYear, endYear)
                    },
                    enabled = title.isNotBlank() && body.isNotBlank() && selectedSources.isNotEmpty() && yearsValid
                ) { Text("Save scene") }
            },
            dismissButton = { TextButton(onClick = { creatingScene = false }) { Text("Cancel") } }
        )
    }

    val editingScene = editingSceneId?.let { id -> state.vault.scenes.firstOrNull { it.id == id } }
    if (editingScene != null) {
        var title by remember(editingScene.id, editingScene.updatedAt) { mutableStateOf(editingScene.title) }
        var body by remember(editingScene.id, editingScene.updatedAt) { mutableStateOf(editingScene.polishedMd) }
        var chapterId by remember(editingScene.id) { mutableStateOf(editingScene.chapterId) }
        var yearStart by remember(editingScene.id) { mutableStateOf(editingScene.yearStart?.toString().orEmpty()) }
        var yearEnd by remember(editingScene.id) { mutableStateOf(editingScene.yearEnd?.toString().orEmpty()) }
        var selectedSources by remember(editingScene.id) { mutableStateOf(editingScene.sourceUtteranceIds.toSet()) }
        var awaitingSave by remember(editingScene.id) { mutableStateOf(false) }
        var inlineError by remember(editingScene.id) { mutableStateOf<String?>(null) }
        var pendingTitle by remember(editingScene.id) { mutableStateOf("") }
        var pendingBody by remember(editingScene.id) { mutableStateOf("") }
        LaunchedEffect(state.error) {
            if (awaitingSave && state.error != null) { inlineError = state.error; awaitingSave = false }
        }
        LaunchedEffect(state.vault.scenes) {
            val saved = state.vault.scenes.firstOrNull { it.id == editingScene.id }
            if (awaitingSave && saved != null && saved.title == pendingTitle && saved.polishedMd == pendingBody) {
                editingSceneId = null
            }
        }
        val analyzer = remember(state.proseLexicon) { ProseCoachAnalyzer(state.proseLexicon) }
        val hits = remember(body, analyzer) { analyzer.analyze(body) }
        val startYear = yearStart.toIntOrNull()
        val endYear = yearEnd.toIntOrNull()
        val yearsValid = (yearStart.isBlank() || startYear != null) && (yearEnd.isBlank() || endYear != null) &&
            (startYear == null || endYear == null || endYear >= startYear)
        AlertDialog(
            onDismissRequest = { editingSceneId = null },
            title = { Text("Edit & polish scene") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()).heightIn(max = 600.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(title, { title = it }, label = { Text("Scene title") },
                        modifier = Modifier.fillMaxWidth())
                    ChapterSelector(chapters, chapterId) { chapterId = it }
                    OutlinedTextField(body, { body = it }, label = { Text("Polished scene") },
                        modifier = Modifier.fillMaxWidth(), minLines = 6, maxLines = 14)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(yearStart, { yearStart = it.filter(Char::isDigit) },
                            label = { Text("Era year start") }, modifier = Modifier.weight(1f), singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                        OutlinedTextField(yearEnd, { yearEnd = it.filter(Char::isDigit) },
                            label = { Text("Era year end") }, modifier = Modifier.weight(1f), singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                    }
                    if (!yearsValid) Text("Era years must be valid and in order.", color = MaterialTheme.colorScheme.error)
                    inlineError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                    Text("Linked immutable sources", style = MaterialTheme.typography.titleSmall)
                    userUtterances.forEach { utterance ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(
                                checked = utterance.id in selectedSources,
                                onCheckedChange = { checked ->
                                    selectedSources = if (checked) selectedSources + utterance.id else selectedSources - utterance.id
                                }
                            )
                            Text("#${utterance.id} · ${utterance.verbatimText.take(140)}",
                                Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    HorizontalDivider()
                    Text("Prose polish · suggestions only", style = MaterialTheme.typography.titleMedium)
                    Text("Tap a suggestion to replace only that phrase. Nothing changes until you tap Save scene.",
                        style = MaterialTheme.typography.bodySmall)
                    if (hits.isEmpty()) Text("No coaching hits in this draft.")
                    hits.forEach { hit ->
                        Card(Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text("\"${hit.phrase}\" · ${hit.category}", style = MaterialTheme.typography.titleSmall)
                                Text(hit.coachingTip, style = MaterialTheme.typography.bodySmall)
                                hit.suggestions.forEach { suggestion ->
                                    TextButton(onClick = { body = analyzer.applySuggestion(body, hit, suggestion) }) {
                                        Text(if (suggestion.replacement.isBlank()) "Cut hedge" else "Use \"${suggestion.replacement}\"")
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingTitle = title; pendingBody = body
                        inlineError = null
                        awaitingSave = true
                        onSaveScene(editingScene.copy(chapterId = chapterId, title = title, polishedMd = body,
                            yearStart = startYear, yearEnd = endYear,
                            sourceUtteranceIds = selectedSources.sorted()))
                    },
                    enabled = title.isNotBlank() && body.isNotBlank() && selectedSources.isNotEmpty() && yearsValid
                ) { Text("Save scene") }
            },
            dismissButton = { TextButton(onClick = { editingSceneId = null }) { Text("Cancel") } }
        )
    }
confirmDeleteChapter?.let { chapter ->
    AlertDialog(onDismissRequest = { confirmDeleteChapter = null }, title = { Text("Delete chapter?") },
        text = { Text("\"${chapter.title}\" will be removed. Its scenes become unbound; original utterances are kept.") },
        confirmButton = {
            TextButton(onClick = { onDeleteChapter(chapter.id); confirmDeleteChapter = null }) { Text("Delete") }
        },
        dismissButton = { TextButton(onClick = { confirmDeleteChapter = null }) { Text("Cancel") } })
}
confirmDeleteScene?.let { scene ->
    AlertDialog(onDismissRequest = { confirmDeleteScene = null }, title = { Text("Delete scene?") },
        text = { Text("\"${scene.title}\" will be removed. Its source utterances stay untouched.") },
        confirmButton = {
            TextButton(onClick = { onDeleteScene(scene.id); confirmDeleteScene = null }) { Text("Delete") }
        },
        dismissButton = { TextButton(onClick = { confirmDeleteScene = null }) { Text("Cancel") } })
}
confirmDeleteEntity?.let { entity ->
    AlertDialog(onDismissRequest = { confirmDeleteEntity = null }, title = { Text("Delete cast entry?") },
        text = { Text("${entity.realName} and its mention links will be removed from the dossier.") },
        confirmButton = {
            TextButton(onClick = { onDeleteEntity(entity.id); confirmDeleteEntity = null }) { Text("Delete") }
        },
        dismissButton = { TextButton(onClick = { confirmDeleteEntity = null }) { Text("Cancel") } })
}
confirmDeleteLoop?.let { loop ->
    AlertDialog(onDismissRequest = { confirmDeleteLoop = null }, title = { Text("Delete open loop?") },
        text = { Text(loop.question) },
        confirmButton = {
            TextButton(onClick = { onDeleteOpenLoop(loop.id); confirmDeleteLoop = null }) { Text("Delete") }
        },
        dismissButton = { TextButton(onClick = { confirmDeleteLoop = null }) { Text("Cancel") } })
}
}

@Composable
private fun SceneBlock(
    scene: Scene,
    utterancesById: Map<Long, com.sovereign.memoirforge.data.Utterance>,
    highlightedUtteranceId: Long?,
    playingPath: String?,
    onPlay: (String) -> Unit,
    onDelete: () -> Unit,
    onEdit: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(scene.title, style = MaterialTheme.typography.titleMedium)
        val years = listOfNotNull(scene.yearStart, scene.yearEnd)
        if (years.isNotEmpty()) Text("Era: ${years.min()}–${years.max()}", style = MaterialTheme.typography.bodySmall)
        Text(scene.polishedMd)
        Text("Linked immutable sources", style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.secondary)
        scene.sourceUtteranceIds.forEach { id ->
            utterancesById[id]?.let { utterance ->
                Column(
                    Modifier.fillMaxWidth()
                        .background(if (highlightedUtteranceId == id) MaterialTheme.colorScheme.primaryContainer
                            else MaterialTheme.colorScheme.surface)
                        .padding(6.dp)
                ) {
                    Text("#$id · ${utterance.speaker} · ${utterance.confidence}\n${utterance.verbatimText}",
                        style = MaterialTheme.typography.bodySmall)
                    utterance.audioPath?.let { path ->
                        TextButton(onClick = { onPlay(path) }) {
                            Text(if (playingPath == path) "Stop original audio" else "Play original audio")
                        }
                    }
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(onClick = onEdit) { Text("Edit & polish scene") }
            TextButton(onClick = onDelete) { Text("Delete scene") }
        }
    }
}

@Composable
private fun MentionBlock(
    mention: EntityMentionView,
    playingPath: String?,
    onPlay: (String) -> Unit,
    onJump: (Long) -> Unit
) {
    Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceVariant).padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("Utterance #${mention.utteranceId} · ${mention.mentionedYear?.let { "year $it" } ?: "year unknown"} · " +
            (mention.mentionedAge?.let { "age $it" } ?: "age unknown"), style = MaterialTheme.typography.bodySmall)
        Text(mention.utteranceText)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(onClick = { onJump(mention.utteranceId) }) { Text("Jump to utterance") }
            mention.utteranceAudioPath?.let { path ->
                TextButton(onClick = { onPlay(path) }) {
                    Text(if (playingPath == path) "Stop audio" else "Play audio")
                }
            }
        }
    }
}

@Composable
private fun ChapterSelector(chapters: List<Chapter>, selectedId: Long?, onSelect: (Long?) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("Chapter", style = MaterialTheme.typography.titleSmall)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            item {
                FilterChip(selectedId == null, { onSelect(null) }, label = { Text("Unbound") })
            }
            items(chapters, key = { "selector-${it.id}" }) { chapter ->
                FilterChip(selectedId == chapter.id, { onSelect(chapter.id) }, label = { Text(chapter.title) })
            }
        }
    }
}

@Composable
private fun ExportToggle(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
