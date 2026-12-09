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

/**
 * Substitutes entity real names with their pseudonyms.
 *
 * Full names always win (longest match first). A PERSON whose real name has
 * several words also gets a first-name alias when that first name belongs to
 * exactly one person, so "Renée O'Brien" -> "Rosa Quinn" also covers a bare
 * "Renée" and a possessive "Renée's". A first name shared by two people is
 * never auto-substituted (it would misattribute one to the other); it is
 * reported through [ambiguousFirstNames] so the export footer can say so.
 */
class PseudonymSubstitutor(entities: List<Entity>) {
    private data class Replacement(val match: String, val replacement: String)

    private val people = entities.filter {
        it.type == EntityType.PERSON && it.realName.isNotBlank() && it.pseudonym.isNotBlank()
    }
    private val firstNameCounts =
        people.groupingBy { firstName(it.realName).lowercase(Locale.ROOT) }.eachCount()

    /** Shared first names that were deliberately left unsubstituted, sorted. */
    val ambiguousFirstNames: List<String> = people
        .map { firstName(it.realName) }
        .filter { firstNameCounts.getValue(it.lowercase(Locale.ROOT)) > 1 }
        .distinctBy { it.lowercase(Locale.ROOT) }
        .sorted()

    private val replacements: List<Replacement> = buildList {
        val full = entities.filter { it.realName.isNotBlank() && it.pseudonym.isNotBlank() }
            .sortedWith(
                compareByDescending<Entity> { it.realName.length }
                    .thenBy { typePrecedence(it.type) }
                    .thenBy { it.id }
            )
            .distinctBy { it.realName.lowercase(Locale.ROOT) }
        full.forEach { add(Replacement(it.realName, it.pseudonym)) }
        val known = full.map { it.realName.lowercase(Locale.ROOT) }.toMutableSet()
        people.forEach { person ->
            val name = firstName(person.realName)
            val key = name.lowercase(Locale.ROOT)
            val alias = firstName(person.pseudonym)
            if (isMultiWord(person.realName) && alias.isNotBlank() &&
                firstNameCounts.getValue(key) == 1 && known.add(key)
            ) {
                add(Replacement(name, alias))
            }
        }
    }.sortedByDescending { it.match.length }

    // O(1) lookup per match (R-21): the alternation regex already finds the candidate span,
    // so the per-match scan is a map get, not a linear sweep over every entity.
    private val lookup = replacements.associate { it.match.lowercase(Locale.ROOT) to it.replacement }
    private val pattern = replacements.takeIf { it.isNotEmpty() }?.let { ordered ->
        // `-` and `_` count as word characters for the boundary (R-19): "Mary-Jane" and
        // "Mary_Jane" are compound names, not a bare "Mary" followed by a separator, so a
        // "Mary" entity must not half-substitute them.
        Regex("(?<![\\p{L}\\p{N}_-])(" + ordered.joinToString("|") { Regex.escape(it.match) } +
            ")(?![\\p{L}\\p{N}_-])", RegexOption.IGNORE_CASE)
    }

    fun apply(text: String): String {
        val regex = pattern ?: return text
        return regex.replace(text) { match ->
            val replacement = lookup[match.value.lowercase(Locale.ROOT)]
            if (replacement == null) match.value else preserveCase(match.value, replacement)
        }
    }

    private fun firstName(name: String): String = name.trim().split(Regex("\\s+")).first()

    private fun isMultiWord(name: String): Boolean = name.trim().split(Regex("\\s+")).size > 1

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
        val body = StringBuilder()
        exportTo(body, snapshot, request, exportedAt)
        return body.toString().trimEnd() + "\n"
    }

    // P12 (R-20): streaming entry point. Emits chapter-by-chapter into any Appendable,
    // so a large vault can be written to a file without holding the whole document
    // (plus a second full copy as bytes) in RAM. The emitted text is the raw, untrimmed
    // document — export() is exportTo() plus trimEnd() + one trailing newline, and the
    // streaming write path restores exactly that shape with TrailingNewlineTrimmingAppendable.
    fun exportTo(out: Appendable, snapshot: VaultSnapshot, request: MemoirExportRequest,
                 exportedAt: Long = System.currentTimeMillis()) {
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
        val body = out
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
            if (request.usePseudonyms && substitutor.ambiguousFirstNames.isNotEmpty()) {
                body.append(" · Shared first names left unsubstituted: ")
                    .append(substitutor.ambiguousFirstNames.joinToString(", "))
            }
            // BR-17: a single-chapter file must say so in the file itself, or
            // a user archiving chapter-by-chapter mistakes one chapter for
            // the whole memoir. The chapter title goes through `rendered`
            // so a pseudonymised export never leaks the real title here.
            // A full export carries no scope segment (asserted in tests).
            if (selected != null) {
                body.append(" · Scope: chapter \"").append(rendered(selected.title))
                    .append("\" only (1 of ").append(chapters.size.toString()).append(" chapters)")
            }
            body.append("*\n")
        }
    }

    private fun appendChapter(body: Appendable, chapter: Chapter, scenes: List<Scene>,
                              rendered: (String) -> String, includeHeading: Boolean) {
        if (includeHeading) body.append("## ").append(rendered(chapter.title)).append("\n\n")
        if (chapter.eraLabel.isNotBlank()) body.append("*Era: ").append(rendered(chapter.eraLabel)).append("*\n\n")
        if (chapter.summaryMd.isNotBlank()) body.append(rendered(chapter.summaryMd)).append("\n\n")
        scenes.forEach { appendScene(body, it, rendered) }
    }

    private fun appendScene(body: Appendable, scene: Scene, rendered: (String) -> String) {
        body.append("### ").append(rendered(scene.title)).append("\n\n")
        val years = listOfNotNull(scene.yearStart, scene.yearEnd)
        if (years.isNotEmpty()) body.append("**Years:** ").append(years.min().toString()).append("–")
            .append(years.max().toString()).append("\n\n")
        body.append(rendered(scene.polishedMd)).append("\n\n")
    }

    private fun appendAppendix(body: Appendable, scenes: List<Scene>, utterances: List<Utterance>,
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
                    .append(" · utterance #").append(source.id.toString()).append("\n\n")
            }
        }
    }

    // R-23: open loops are optional back matter, off by default — a printed memoir should not
    // silently present a resolved narrative while the vault knows which questions are still open.
    // Ordered by priority (1 first), then creation order, mirroring MemoirDatabase.openLoops().
    private fun appendOpenLoops(body: Appendable, loops: List<OpenLoop>, rendered: (String) -> String) {
        val ordered = loops.sortedWith(compareBy<OpenLoop> { it.priority }.thenBy { it.createdAt }.thenBy { it.id })
        if (ordered.isEmpty()) return
        body.append("\n---\n\n## Appendix · Open Questions\n\n")
        ordered.forEach { loop ->
            body.append("- ").append(rendered(loop.question)).append(" (Priority ").append(loop.priority.toString())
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

// P12 (R-20): restores export()'s trimEnd() + one-trailing-newline shape over a stream.
// Trailing '\n's are buffered and only flushed when non-newline content arrives, so a
// document rendered through exportTo() ends with exactly one '\n' after finish() —
// byte-identical to export() for the same input — without ever buffering the document.
internal class TrailingNewlineTrimmingAppendable(private val out: Appendable) : Appendable {
    private var pendingNewlines = 0

    override fun append(csq: CharSequence?): Appendable {
        val text = csq ?: "null"
        for (i in text.indices) append(text[i])
        return this
    }

    override fun append(csq: CharSequence?, start: Int, end: Int): Appendable {
        val text = csq ?: "null"
        for (i in start until end) append(text[i])
        return this
    }

    override fun append(c: Char): Appendable {
        if (c == '\n') {
            pendingNewlines++
        } else {
            flushPending()
            out.append(c)
        }
        return this
    }

    private fun flushPending() {
        repeat(pendingNewlines) { out.append('\n') }
        pendingNewlines = 0
    }

    /** Call when the document is complete: emits exactly one trailing newline. */
    fun finish() {
        if (pendingNewlines > 0) {
            out.append('\n')
            pendingNewlines = 0
        }
    }
}
