// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.

package com.sovereign.memoirforge.editor

import com.sovereign.memoirforge.data.CrutchWord
import com.sovereign.memoirforge.data.Lexeme
import com.sovereign.memoirforge.data.ProseHit
import com.sovereign.memoirforge.data.ProseLexicon
import com.sovereign.memoirforge.data.ProseSuggestion
import java.util.Locale

class ProseCoachAnalyzer(private val lexicon: ProseLexicon) {
    private val crutches = lexicon.crutches
        .filter { it.phrase.isNotBlank() }
        .sortedWith(compareByDescending<CrutchWord> { it.phrase.length }.thenBy { it.phrase })

    fun analyze(text: String): List<ProseHit> {
        if (text.isBlank()) return emptyList()
        val candidates = crutches.flatMap { crutch ->
            val pattern = Regex("(?<![\\p{L}\\p{N}])${Regex.escape(crutch.phrase)}(?![\\p{L}\\p{N}])",
                RegexOption.IGNORE_CASE)
            pattern.findAll(text).map { match ->
                ProseHit(match.range.first, match.range.last + 1, match.value, crutch.category,
                    crutch.coachingTip, suggestionsFor(crutch))
            }.toList()
        }.sortedWith(compareBy<ProseHit> { it.start }
            .thenByDescending { it.end - it.start }
            .thenBy { it.phrase.lowercase(Locale.ROOT) })
        val accepted = mutableListOf<ProseHit>()
        candidates.forEach { hit ->
            if (accepted.none { existing -> existing.start < hit.end && hit.start < existing.end }) accepted += hit
        }
        return accepted
    }

    fun applySuggestion(text: String, hit: ProseHit, suggestion: ProseSuggestion): String {
        require(hit.start in 0..text.length && hit.end in hit.start..text.length) { "The prose hit is stale" }
        require(hit.end - hit.start == hit.phrase.length &&
            text.regionMatches(hit.start, hit.phrase, 0, hit.phrase.length, ignoreCase = true)) {
            "The prose hit no longer matches the draft"
        }
        val replaced = text.replaceRange(hit.start, hit.end, suggestion.replacement)
        if (suggestion.replacement.isNotBlank()) return replaced
        return replaced.replace(Regex(" {2,}"), " ").replace(Regex(" +([,.;:!?])"), "$1")
    }

    private fun suggestionsFor(crutch: CrutchWord): List<ProseSuggestion> {
        if (crutch.category == "HEDGE") return listOf(ProseSuggestion("Cut hedge", ""))
        if (crutch.category == "ABSTRACT_SUMMARY" || crutch.category == "VAGUE_ANCHOR") return emptyList()
        val phrase = crutch.phrase.lowercase(Locale.ROOT)
        val words = Regex("[\\p{L}]+").findAll(phrase).map { it.value }.toList()
        val suggestions = buildList {
            words.forEach { word ->
                lexicon.synonyms[word].orEmpty().forEach { add(ProseSuggestion(it, it)) }
            }
            if (crutch.category == "WEAK_VERB") {
                lexicon.sensoryVerbs
                    .sortedWith(compareBy<Lexeme> { domainOrder(it.sensoryDomain) }.thenBy { it.word })
                    .forEach { add(ProseSuggestion(it.word, it.word)) }
            }
        }
        return suggestions
            .filterNot { it.replacement.equals(crutch.phrase, ignoreCase = true) }
            .distinctBy { it.label.lowercase(Locale.ROOT) }
            .take(4)
    }

    private fun domainOrder(domain: String): Int = when (domain.uppercase(Locale.ROOT)) {
        "SIGHT" -> 0
        "SOUND" -> 1
        "TOUCH" -> 2
        "TASTE" -> 3
        "SMELL" -> 4
        else -> 5
    }
}
