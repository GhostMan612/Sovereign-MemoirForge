// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.

package com.sovereign.memoirforge.editor

import com.sovereign.memoirforge.TestVault
import com.sovereign.memoirforge.data.GrillingPreset
import com.sovereign.memoirforge.data.ProseSuggestion
import java.security.MessageDigest
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ProseCoachAnalyzerTest {
    @get:Rule val temporary = TemporaryFolder()
    private lateinit var vault: TestVault
    private lateinit var analyzer: ProseCoachAnalyzer

    @Before fun setUp() {
        vault = TestVault(temporary.root)
        analyzer = ProseCoachAnalyzer(vault.lexical.proseLexicon())
    }

    @After fun tearDown() { vault.close() }

    @Test fun detectsEverySeededCrutchCategoryWithSourceSpans() {
        val text = "Back then it was crazy, and I kind of went to the shop."
        val hits = analyzer.analyze(text)
        assertEquals(listOf("Back then", "it was crazy", "kind of", "went to"), hits.map { it.phrase })
        assertEquals(
            listOf("VAGUE_ANCHOR", "ABSTRACT_SUMMARY", "HEDGE", "WEAK_VERB"),
            hits.map { it.category }
        )
        hits.forEach { hit ->
            assertEquals(hit.phrase, text.substring(hit.start, hit.end))
            assertTrue(hit.coachingTip.isNotBlank())
        }
    }

    @Test fun coOccurringWeakVerbStillOffersChipsWhileVagueHitsOfferNone() {
        // m-17: the category-scoping half. The original test would still pass
        // if suggestionsFor() returned emptyList() unconditionally (global
        // suppression); this pins the co-occurrence: a WEAK_VERB hit in the
        // same text as VAGUE_ANCHOR / ABSTRACT_SUMMARY hits still offers chips.
        val hits = analyzer.analyze("Back then it was crazy and we went to the garage.")
        assertTrue(hits.any { it.category == "VAGUE_ANCHOR" })
        assertTrue(hits.any { it.category == "ABSTRACT_SUMMARY" })
        val weakVerb = hits.single { it.category == "WEAK_VERB" }
        assertEquals("went to", weakVerb.phrase)
        assertTrue(weakVerb.suggestions.isNotEmpty())
        hits.filter { it.category == "VAGUE_ANCHOR" || it.category == "ABSTRACT_SUMMARY" }
            .forEach { assertTrue("No word-replacement chips for ${it.category}", it.suggestions.isEmpty()) }
    }

    @Test fun abstractAndVagueHitsOfferNoWordReplacementChips() {
        val hits = analyzer.analyze("Back then it was crazy and i was scared.")
        assertTrue(hits.isNotEmpty())
        assertTrue(hits.all { it.suggestions.isEmpty() })
        assertTrue(hits.all { it.category == "VAGUE_ANCHOR" || it.category == "ABSTRACT_SUMMARY" })
    }

    @Test fun matchingIsCaseInsensitiveButRespectsWordBoundaries() {
        assertEquals(listOf("BACK THEN", "literally"), analyzer.analyze("BACK THEN, literally.").map { it.phrase })
        assertTrue(analyzer.analyze("back thenish and literallyness stayed literal.").isEmpty())
    }

    @Test fun sensoryVerbSuggestionsAreOfferedWithoutRewritingTheDraft() {
        val text = "We went to the old garage."
        val hit = analyzer.analyze(text).single()
        assertEquals("WEAK_VERB", hit.category)
        assertTrue(hit.suggestions.isNotEmpty())
        assertTrue(hit.suggestions.all { suggestion ->
            vault.lexical.sensoryVerbs().any { it.word.equals(suggestion.replacement, ignoreCase = true) } ||
                vault.lexical.proseLexicon().synonyms.values.flatten().contains(suggestion.replacement)
        })
        val sensorySuggestion = hit.suggestions.first { it.replacement == "flicker" }
        assertEquals("We flicker the old garage.", analyzer.applySuggestion(text, hit, sensorySuggestion))
    }

    @Test fun synonymSuggestionsComeFromTheReadOnlyLexicon() {
        val text = "The dishes clatter in the sink."
        val hits = analyzer.analyze(text)
        assertTrue(hits.isEmpty())
        val lexicon = vault.lexical.proseLexicon()
        assertEquals(listOf("rattle", "crash"), lexicon.synonyms["clatter"])
        assertTrue(lexicon.sensoryVerbs.any { it.word == "clatter" && it.sensoryDomain == "SOUND" })
    }

    @Test fun hedgeSuggestionOnlyCutsTheHedgeWhenTapped() {
        val text = "It was kind of bright."
        val hit = analyzer.analyze(text).single()
        assertEquals("HEDGE", hit.category)
        assertEquals(listOf(ProseSuggestion("Cut hedge", "")), hit.suggestions)
        assertEquals("It was bright.", analyzer.applySuggestion(text, hit, hit.suggestions.single()))
    }

    @Test fun staleHitsAreRejectedInsteadOfEditingTheWrongWords() {
        val original = "Back then we left."
        val hit = analyzer.analyze(original).single()
        assertThrows(IllegalArgumentException::class.java) {
            analyzer.applySuggestion("Later we left.", hit, ProseSuggestion("In 1995", "In 1995"))
        }
    }

    @Test fun analysisLeavesLexicalSeedAndMemoirVaultUnchanged() {
        val before = MessageDigest.getInstance("SHA-256").digest(vault.referenceFile.readBytes())
        val session = vault.memoir.createSession("Private", GrillingPreset.PORCH)
        val utterance = vault.memoir.appendUtterance(session, "Back then I kind of went to some place.")
        val snapshot = vault.memoir.snapshot()

        analyzer.analyze(utteranceText(utterance)).forEach { hit ->
            val suggestion = hit.suggestions.firstOrNull()
            if (suggestion != null) analyzer.applySuggestion(utteranceText(utterance), hit, suggestion)
        }

        assertArrayEquals(before, MessageDigest.getInstance("SHA-256").digest(vault.referenceFile.readBytes()))
        assertEquals(snapshot.utterances.single().verbatimText, "Back then I kind of went to some place.")
        assertThrows(Exception::class.java) { vault.lexicalSql.execute("DELETE FROM crutch_words") }
    }

    private fun utteranceText(id: Long): String = vault.memoir.utterances().single { it.id == id }.verbatimText
}
