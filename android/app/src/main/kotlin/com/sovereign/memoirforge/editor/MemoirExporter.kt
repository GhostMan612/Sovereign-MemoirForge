// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.

package com.sovereign.memoirforge.editor

import com.sovereign.memoirforge.data.Chapter
import com.sovereign.memoirforge.data.Confidence
import com.sovereign.memoirforge.data.Entity
import com.sovereign.memoirforge.data.EntityType
import com.sovereign.memoirforge.data.MemoirExportRequest
import com.sovereign.memoirforge.data.OpenLoop
import com.sovereign.memoirforge.data.Scene
import com.sovereign.memoirforge.data.Utterance
import com.sovereign.memoirforge.data.VaultSnapshot
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

class PseudonymSubstitutor(entities: List<Entity>) {
    private val replacements = entities
        .filter { it.realName.isNotBlank() && it.pseudonym.isNotBlank() }
        .sortedWith(
            compareByDescending<Entity> { it.realName.length }
                .thenBy { typePrecedence(it.type) }
                .thenBy { it.id }
        )
        .distinctBy { it.realName.lowercase(Locale.ROOT) }
    // O(1) lookup per match (R-21): the alternation regex already finds the candidate span,
    // so the per-match scan is a map get, not a linear sweep over every entity.
    private val lookup = replacements.associateBy { it.realName.lowercase(Locale.ROOT) }
    private val pattern = replacements.takeIf { it.isNotEmpty() }?.let { ordered ->
        // `-` and `_` count as word characters for the boundary (R-19): "Mary-Jane" and
        // "Mary_Jane" are compound names, not a bare "Mary" followed by a separator, so a
        // "Mary" entity must not half-substitute them.
        Regex("(?<![\\p{L}\\p{N}_-])(" + ordered.joinToString("|") { Regex.escape(it.realName) } +
            ")(?![\\p{L}\\p{N}_-])", RegexOption.IGNORE_CASE)
    }

    fun apply(text: String): String {
        val regex = pattern ?: return text
        return regex.replace(text) { match ->
            val entity = lookup[match.value.lowercase(Locale.ROOT)]
            if (entity == null) match.value else preserveCase(match.value, entity.pseudonym)
        }
    }

    private fun typePrecedence(type: EntityType): Int = when (type) {
        EntityType.PERSON -> 0
        EntityType.PLACE -> 1
        EntityType.EVENT -> 2
    }

    private fun preserveCase(original: String, replacement: String): String {
        val letters = original.filter { it.isLetter() }
        val words = Regex("[\\p{L}]+").findAll(original).map { it.value }.toList()
        val titleCased = words.isNotEmpty() && words.all { word ->
            word.first().isUpperCase() && word.drop(1).none { it.isUpperCase() }
        }
        return when {
            letters.isEmpty() -> replacement
            letters.all { it.isUpperCase() } -> replacement.uppercase(Locale.ROOT)
            letters.all { it.isLowerCase() } -> replacement.lowercase(Locale.ROOT)
            titleCased -> replacement.split(' ').joinToString(" ") { word ->
                word.replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.ROOT) else it.toString() }
            }
            else -> replacement
        }
    }
}

object MemoirExporter {
    private val timestampFormat = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm 'UTC'", Locale.ROOT)

    fun export(snapshot: VaultSnapshot, request: MemoirExportRequest,
               exportedAt: Long = System.currentTimeMillis()): String {
        val substitutor = PseudonymSubstitutor(snapshot.entities)
        fun rendered(value: String) = if (request.usePseudonyms) substitutor.apply(value) else value
        val chapters = snapshot.chapters.sortedWith(compareBy<Chapter> { it.orderIndex }.thenBy { it.id })
        val selected = request.chapterId?.let { id ->
            chapters.singleOrNull { it.id == id } ?: error("The selected chapter no longer exists")
        }
        val scenesByChapter = snapshot.scenes
            .sortedWith(compareBy<Scene> { it.yearStart ?: Int.MAX_VALUE }
                .thenBy { it.title.lowercase(Locale.ROOT) }.thenBy { it.id })
            .groupBy { it.chapterId }
        val includedChapters = if (selected == null) chapters else listOf(selected)
        val includedScenes = includedChapters.flatMap { scenesByChapter[it.id].orEmpty() } +
            if (selected == null) scenesByChapter[null].orEmpty() else emptyList()
        val title = rendered(request.title.ifBlank { selected?.title ?: "Sovereign Memoir" })
        val body = StringBuilder()
        body.append("# ").append(title).append("\n\n")
        includedChapters.forEach { chapter ->
            appendChapter(body, chapter, scenesByChapter[chapter.id].orEmpty(), ::rendered, selected == null)
        }
        if (selected == null) {
            val unbound = scenesByChapter[null].orEmpty()
            if (unbound.isNotEmpty()) {
                body.append("## Unbound scenes\n\n")
                unbound.forEach { appendScene(body, it, ::rendered) }
            }
        }
        if (request.includeAppendix) appendAppendix(body, includedScenes, snapshot.utterances, ::rendered)
        if (request.includeOpenLoops) appendOpenLoops(body, snapshot.openLoops, ::rendered)
        if (request.includeMetadata) {
            body.append("\n---\n\n*Exported ")
                .append(Instant.ofEpochMilli(exportedAt).atZone(ZoneOffset.UTC).format(timestampFormat))
                .append(" · Confidence tags: ").append(confidenceTags(includedScenes, snapshot.utterances))
                .append(" · Era range: ").append(eraRange(includedScenes))
                .append(" · Pseudonyms: ").append(if (request.usePseudonyms) "applied" else "off")
                .append("*\n")
        }
        return body.toString().trimEnd() + "\n"
    }

    private fun appendChapter(body: StringBuilder, chapter: Chapter, scenes: List<Scene>,
                              rendered: (String) -> String, includeHeading: Boolean) {
        if (includeHeading) body.append("## ").append(rendered(chapter.title)).append("\n\n")
        if (chapter.eraLabel.isNotBlank()) body.append("*Era: ").append(rendered(chapter.eraLabel)).append("*\n\n")
        if (chapter.summaryMd.isNotBlank()) body.append(rendered(chapter.summaryMd)).append("\n\n")
        scenes.forEach { appendScene(body, it, rendered) }
    }

    private fun appendScene(body: StringBuilder, scene: Scene, rendered: (String) -> String) {
        body.append("### ").append(rendered(scene.title)).append("\n\n")
        val years = listOfNotNull(scene.yearStart, scene.yearEnd)
        if (years.isNotEmpty()) body.append("**Years:** ").append(years.min()).append("–")
            .append(years.max()).append("\n\n")
        body.append(rendered(scene.polishedMd)).append("\n\n")
    }

    private fun appendAppendix(body: StringBuilder, scenes: List<Scene>, utterances: List<Utterance>,
                               rendered: (String) -> String) {
        val byId = utterances.associateBy { it.id }
        val sourceIds = scenes.flatMap { it.sourceUtteranceIds }.distinct()
        val sources = sourceIds.mapNotNull { byId[it] }
        if (sources.isEmpty()) return
        body.append("\n---\n\n## Appendix · Verbatim Sources\n\n")
        scenes.forEach { scene ->
            val linked = scene.sourceUtteranceIds.distinct().mapNotNull { byId[it] }
            if (linked.isEmpty()) return@forEach
            body.append("### ").append(rendered(scene.title)).append("\n\n")
            linked.forEach { source ->
                body.append("> ").append(rendered(source.verbatimText).replace("\n", "\n> ")).append("\n>\n")
                body.append("> ").append(source.speaker.name).append(" · ").append(source.confidence.name)
                    .append(" · utterance #").append(source.id).append("\n\n")
            }
        }
    }

    // R-23: open loops are optional back matter, off by default — a printed memoir should not
    // silently present a resolved narrative while the vault knows which questions are still open.
    // Ordered by priority (1 first), then creation order, mirroring MemoirDatabase.openLoops().
    private fun appendOpenLoops(body: StringBuilder, loops: List<OpenLoop>, rendered: (String) -> String) {
        val ordered = loops.sortedWith(compareBy<OpenLoop> { it.priority }.thenBy { it.createdAt }.thenBy { it.id })
        if (ordered.isEmpty()) return
        body.append("\n---\n\n## Appendix · Open Questions\n\n")
        ordered.forEach { loop ->
            body.append("- ").append(rendered(loop.question)).append(" (Priority ").append(loop.priority)
                .append(" · ").append(loop.topicTag).append(")\n")
        }
        body.append("\n")
    }

    private fun confidenceTags(scenes: List<Scene>, utterances: List<Utterance>): String {
        val byId = utterances.associateBy { it.id }
        val present = scenes.flatMap { it.sourceUtteranceIds }.mapNotNull { byId[it]?.confidence }
            .toSet()
        val ordered = Confidence.entries.filter { it in present }
        return if (ordered.isEmpty()) "none recorded" else ordered.joinToString(", ") { it.name }
    }

    private fun eraRange(scenes: List<Scene>): String {
        val years = scenes.flatMap { listOfNotNull(it.yearStart, it.yearEnd) }
        if (years.isEmpty()) return "not specified"
        val first = years.min()
        val last = years.max()
        return if (first == last) "$first" else "$first–$last"
    }
}
