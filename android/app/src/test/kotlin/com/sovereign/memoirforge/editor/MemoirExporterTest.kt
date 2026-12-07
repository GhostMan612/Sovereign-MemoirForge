// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.

package com.sovereign.memoirforge.editor

import com.sovereign.memoirforge.TestVault
import com.sovereign.memoirforge.data.*
import kotlin.system.measureTimeMillis
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class MemoirExporterTest {
    @get:Rule val temporary = TemporaryFolder()
    private lateinit var vault: TestVault

    @Before fun setUp() { vault = TestVault(temporary.root) }
    @After fun tearDown() { vault.close() }

    @Test fun fullExportHasOrderedMarkdownAndMetadataFooter() {
        val source = source("John Doe met Mary in the garage.")
        val firstChapter = vault.memoir.createChapter("Early years", "1990s", "A beginning.")
        val secondChapter = vault.memoir.createChapter("Later years", "2000s", "A departure.")
        vault.memoir.createScene("Garage morning", "John Doe opened the garage.", listOf(source),
            firstChapter, 1990, 1991)
        vault.memoir.createScene("Leaving town", "Mary watched John Doe leave.", listOf(source),
            secondChapter, 2003, 2003)
        vault.memoir.moveChapter(secondChapter, -1)

        val markdown = MemoirExporter.export(
            vault.memoir.snapshot(),
            MemoirExportRequest("Our Story", includeMetadata = true),
            exportedAt = 0L
        )

        assertTrue(markdown.startsWith("# Our Story\n"))
        assertTrue(markdown.indexOf("## Later years") < markdown.indexOf("## Early years"))
        assertTrue(markdown.contains("### Leaving town"))
        assertTrue(markdown.contains("**Years:** 2003–2003"))
        assertTrue(markdown.contains("**Years:** 1990–1991"))
        assertTrue(markdown.contains("*Era: 2000s*"))
        assertTrue(markdown.contains("*Exported 1970-01-01 00:00 UTC"))
        assertTrue(markdown.contains("Confidence tags: VERIFIED"))
        assertTrue(markdown.contains("Era range: 1990–2003"))
        assertTrue(markdown.endsWith("Pseudonyms: off*\n"))
    }

    @Test fun pseudonymSubstitutionIsLongestFirstAndCasePreserving() {
        vault.memoir.upsertEntity(EntityType.PERSON, "John", "Jack")
        vault.memoir.upsertEntity(EntityType.PERSON, "John Doe", "JD")

        val substituted = PseudonymSubstitutor(vault.memoir.entities()).apply(
            "JOHN DOE met John Doe and John. john doe waved; JohnDoe stayed. John Doe's coat remained."
        )

        assertEquals("JD met JD and Jack. jd waved; JohnDoe stayed. JD's coat remained.", substituted)
    }

    @Test fun pseudonymExportCoversTitlesScenesAndAppendixWithoutMutatingVault() {
        val source = source("JOHN DOE met John in the garage.", Confidence.FUZZY)
        vault.memoir.upsertEntity(EntityType.PERSON, "John", "Jack")
        vault.memoir.upsertEntity(EntityType.PERSON, "John Doe", "JD")
        val chapter = vault.memoir.createChapter("John Doe arrives", "1990s", "John Doe arrives.")
        vault.memoir.createScene("John Doe at the garage", "John Doe opened the door for John.", listOf(source),
            chapter, 1990, 1990)
        val before = vault.memoir.snapshot()

        val markdown = MemoirExporter.export(
            before,
            MemoirExportRequest("John Doe memoir", usePseudonyms = true, includeAppendix = true),
            exportedAt = 0L
        )
        val after = vault.memoir.snapshot()

        assertTrue(markdown.contains("# JD memoir"))
        assertTrue(markdown.contains("### JD at the garage"))
        assertTrue(markdown.contains("JD opened the door for Jack."))
        assertTrue(markdown.contains("## Appendix · Verbatim Sources"))
        assertTrue(markdown.contains("> JD met Jack in the garage."))
        assertTrue(markdown.contains("> USER · FUZZY · utterance #"))
        assertFalse(markdown.contains("John Doe"))
        assertEquals(before, after)
        assertEquals("JOHN DOE met John in the garage.", after.utterances.single().verbatimText)
        assertEquals("John Doe opened the door for John.", after.scenes.single().polishedMd)
        assertEquals(setOf("JD", "Jack"), after.entities.map { it.pseudonym }.toSet())
    }

    @Test fun selectedChapterExportExcludesOtherChaptersAndTheirAppendixSources() {
        val firstSource = source("John arrived in the village.")
        val secondSource = source("John left the village.")
        val firstChapter = vault.memoir.createChapter("Arrival", "1990", "")
        val secondChapter = vault.memoir.createChapter("Departure", "2000", "")
        vault.memoir.createScene("Arrival scene", "John arrived.", listOf(firstSource), firstChapter, 1990, 1990)
        vault.memoir.createScene("Departure scene", "John left.", listOf(secondSource), secondChapter, 2000, 2000)

        val markdown = MemoirExporter.export(
            vault.memoir.snapshot(),
            MemoirExportRequest("Selected export", chapterId = secondChapter,
                includeAppendix = true, includeMetadata = false),
            exportedAt = 0L
        )

        assertTrue(markdown.contains("### Departure scene"))
        assertTrue(markdown.contains("John left the village."))
        assertFalse(markdown.contains("Arrival scene"))
        assertFalse(markdown.contains("John arrived."))
        assertFalse(markdown.contains("Exported"))
        assertTrue(markdown.contains("Pseudonyms:") == false)
    }

    @Test fun multiwordTitleCaseDuplicatePrecedenceAndPunctuationNamesAreHandled() {
        vault.memoir.upsertEntity(EntityType.PLACE, "John", "Johntown")
        vault.memoir.upsertEntity(EntityType.PERSON, "John", "Jack")
        vault.memoir.upsertEntity(EntityType.PERSON, "Mary Ann", "marianne")
        vault.memoir.upsertEntity(EntityType.PERSON, "C.J.", "CJ")
        vault.memoir.upsertEntity(EntityType.PERSON, "O'Brien", "OB")

        val substituted = PseudonymSubstitutor(vault.memoir.entities()).apply(
            "Mary Ann waved at John. C.J. met O'Brien's ghost."
        )

        assertEquals("Marianne waved at Jack. CJ met OB's ghost.", substituted)
    }

    @Test fun blankPseudonymsNeverReplaceRealNames() {
        vault.memoir.upsertEntity(EntityType.PERSON, "Mary", "")
        assertEquals("Mary stayed.", PseudonymSubstitutor(vault.memoir.entities()).apply("Mary stayed."))
    }

    // R-19: `-` and `_` are word characters for the substitution boundary, so a compound
    // name is never half-substituted — but the bare name on its own still substitutes.
    @Test fun hyphenAndUnderscoreBoundariesDoNotHalfSubstituteCompoundNames() {
        vault.memoir.upsertEntity(EntityType.PERSON, "Mary", "Jack")
        val substituted = PseudonymSubstitutor(vault.memoir.entities()).apply(
            "Mary-Jane stayed. Mary_Jane stayed. Mary stayed."
        )
        assertEquals("Mary-Jane stayed. Mary_Jane stayed. Jack stayed.", substituted)
    }

    @Test fun hyphenatedEntityNameSubstitutesAsAWholeButNotItsPrefix() {
        val whole = PseudonymSubstitutor(
            listOf(Entity(1, EntityType.PERSON, "Anne-Marie", "Annie", "", "")))
        assertEquals("Annie arrived.", whole.apply("Anne-Marie arrived."))
        val prefix = PseudonymSubstitutor(
            listOf(Entity(2, EntityType.PERSON, "Anne", "Annie", "", "")))
        assertEquals("Anne-Marie arrived.", prefix.apply("Anne-Marie arrived."))
        assertEquals("Annie arrived.", prefix.apply("Anne arrived."))
    }

    // R-21: the per-match lookup is a map get, not a linear scan — 200 entities over a
    // large scene must finish well inside a generous bound.
    @Test fun entityLookupStaysFastOverManyEntities() {
        val entities = (1..200).map {
            Entity(it.toLong(), EntityType.PERSON, "Person$it", "Alias$it", "", "")
        }
        val substitutor = PseudonymSubstitutor(entities)
        val text = buildString {
            repeat(500) { append("Person1 met Person150 and Person200 at the market. ") }
        }
        var result = ""
        val elapsed = measureTimeMillis { result = substitutor.apply(text) }
        assertTrue(result.contains("Alias1 met Alias150 and Alias200 at the market."))
        assertTrue("Substitution took ${elapsed}ms", elapsed < 10_000)
    }

    // R-23: open loops are excluded by default and, when enabled, listed in priority order.
    @Test fun openLoopsAreExcludedFromExportByDefault() {
        val snapshot = VaultSnapshot(
            chapters = listOf(Chapter(1, 0, "Early years", "", "")),
            scenes = listOf(Scene(1, 1, "Garage morning", 1990, 1990, "Oil on the floor.", emptyList(), 0)),
            openLoops = listOf(OpenLoop(1, "Which winter was it?", "recall", 2, null, 0))
        )
        val markdown = MemoirExporter.export(snapshot, MemoirExportRequest("Our Story"), exportedAt = 0L)
        assertFalse(markdown.contains("Open Questions"))
        assertFalse(markdown.contains("Which winter was it?"))
    }

    @Test fun enabledOpenLoopsExportListsThemInPriorityOrder() {
        val snapshot = VaultSnapshot(
            chapters = listOf(Chapter(1, 0, "Early years", "", "")),
            scenes = listOf(Scene(1, 1, "Garage morning", 1990, 1990, "Oil on the floor.", emptyList(), 0)),
            openLoops = listOf(
                OpenLoop(1, "Which winter was it?", "recall", 2, null, 0),
                OpenLoop(2, "Who owned the garage?", "timeline", 1, null, 0),
                OpenLoop(3, "Where did the key go?", "recall", 3, null, 0)
            )
        )
        val markdown = MemoirExporter.export(
            snapshot, MemoirExportRequest("Our Story", includeOpenLoops = true), exportedAt = 0L)
        assertTrue(markdown.contains("## Appendix · Open Questions"))
        val first = markdown.indexOf("Who owned the garage?")
        val second = markdown.indexOf("Which winter was it?")
        val third = markdown.indexOf("Where did the key go?")
        assertTrue(first in 0 until second)
        assertTrue(second in 0 until third)
        assertTrue(markdown.contains("- Who owned the garage? (Priority 1 · timeline)"))
        assertTrue(markdown.contains("- Which winter was it? (Priority 2 · recall)"))
        assertTrue(markdown.contains("- Where did the key go? (Priority 3 · recall)"))
        // An enabled export with no open loops renders no section at all.
        val empty = MemoirExporter.export(
            snapshot.copy(openLoops = emptyList()),
            MemoirExportRequest("Our Story", includeOpenLoops = true), exportedAt = 0L)
        assertFalse(empty.contains("Open Questions"))
    }

    @Test fun openLoopsSectionSitsBetweenAppendixAndFooter() {
        val source = source("John Doe met Mary in the garage.")
        val chapter = vault.memoir.createChapter("Early years", "1990s", "A beginning.")
        vault.memoir.createScene("Garage morning", "John Doe opened the garage.", listOf(source),
            chapter, 1990, 1991)
        vault.memoir.createOpenLoop("Which winter was it?", "recall", 2)
        val markdown = MemoirExporter.export(
            vault.memoir.snapshot(),
            MemoirExportRequest("Our Story", includeAppendix = true, includeOpenLoops = true),
            exportedAt = 0L
        )
        assertTrue(markdown.indexOf("## Appendix · Verbatim Sources") <
            markdown.indexOf("## Appendix · Open Questions"))
        assertTrue(markdown.indexOf("## Appendix · Open Questions") <
            markdown.indexOf("*Exported "))
        assertTrue(markdown.contains("- Which winter was it? (Priority 2 · recall)"))
    }

    // BR-17: a single-chapter export states its scope in the file; a full
    // export carries no scope segment at all.
    @Test fun partialExportStatesItsScopeAndFullExportCarriesNone() {
        val source = source("John Doe met Mary in the garage.")
        val firstChapter = vault.memoir.createChapter("Early years", "1990s", "A beginning.")
        val secondChapter = vault.memoir.createChapter("Later years", "2000s", "A departure.")
        vault.memoir.createScene("Garage morning", "John Doe opened the garage.", listOf(source),
            firstChapter, 1990, 1991)
        vault.memoir.createScene("Leaving town", "Mary watched John Doe leave.", listOf(source),
            secondChapter, 2003, 2003)

        val partial = MemoirExporter.export(
            vault.memoir.snapshot(),
            MemoirExportRequest("Our Story", chapterId = secondChapter, includeMetadata = true),
            exportedAt = 0L
        )
        assertTrue(partial.contains("Scope: chapter \"Later years\" only (1 of 2 chapters)"))
        assertTrue(partial.endsWith("Scope: chapter \"Later years\" only (1 of 2 chapters)*\n"))

        val full = MemoirExporter.export(
            vault.memoir.snapshot(),
            MemoirExportRequest("Our Story", includeMetadata = true),
            exportedAt = 0L
        )
        assertFalse(full.contains("Scope:"))
    }

    @Test fun scopeLineUsesThePseudonymNeverTheRealChapterTitle() {
        vault.memoir.upsertEntity(EntityType.PERSON, "John Doe", "JD")
        val source = source("John Doe met Mary in the garage.")
        val chapter = vault.memoir.createChapter("John Doe years", "1990s", "A beginning.")
        vault.memoir.createScene("Garage morning", "John Doe opened the garage.", listOf(source),
            chapter, 1990, 1991)

        val markdown = MemoirExporter.export(
            vault.memoir.snapshot(),
            MemoirExportRequest("Our Story", chapterId = chapter,
                usePseudonyms = true, includeMetadata = true),
            exportedAt = 0L
        )
        assertTrue(markdown.contains("Scope: chapter \"JD years\" only (1 of 1 chapters)"))
        assertFalse(markdown.contains("John Doe years"))
    }

    private fun source(text: String, confidence: Confidence = Confidence.VERIFIED): Long {
        val session = vault.memoir.createSession("Source", GrillingPreset.PORCH)
        return vault.memoir.appendUtterance(session, text, confidence = confidence)
    }
}
