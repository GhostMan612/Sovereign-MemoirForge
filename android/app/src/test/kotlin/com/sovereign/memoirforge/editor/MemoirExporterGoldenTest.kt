// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.

package com.sovereign.memoirforge.editor

import com.sovereign.memoirforge.data.*
import java.util.Locale
import org.junit.Assert.*
import org.junit.Test

/**
 * P1 (R-16, R-17, R-24): the golden fixture + structural contract + non-leakage tests.
 *
 * The fixture is built programmatically so the test never depends on a database; the
 * expected bytes live in src/test/resources/golden/ and are compared exactly with
 * exportedAt = 0L, so any formatting drift fails loudly in exactly one place.
 * The checked-in goldens were generated from this same fixture by transliterating
 * MemoirExporter.export; if the exporter changes shape, regenerate them from the
 * fixture — never hand-edit the goldens to match a new output.
 */
class MemoirExporterGoldenTest {

    companion object {
        // Exactly 200 chars: "Winter road " (12) x16 + "homeward" (8).
        val longChapterTitle = "Winter road ".repeat(16) + "homeward"

        fun goldenSnapshot() = VaultSnapshot(
            sessions = listOf(
                Session(1, "Source", GrillingPreset.PORCH, 0, null, SessionStatus.RECORDING)
            ),
            utterances = listOf(
                Utterance(1, 1, Speaker.USER, "John Doe met Renée O'Brien in the garage.",
                    null, 0, 0, Confidence.VERIFIED, 0)
            ),
            chapters = listOf(
                Chapter(1, 0, "Early years", "1990s", "A beginning."),
                Chapter(2, 1, longChapterTitle, "", "")
            ),
            scenes = listOf(
                Scene(1, 1, "Garage morning", 1990, 1991,
                    "Renée said, “the garage smelled of acrid oil.”", listOf(1), 0),
                Scene(2, 2, "Leaving town", 2003, 2003,
                    "Mary watched John Doe leave.", emptyList(), 0)
            ),
            entities = listOf(
                Entity(1, EntityType.PERSON, "John Doe", "JD", "", ""),
                Entity(2, EntityType.PERSON, "Renée O'Brien", "Rosa Quinn", "", ""),
                Entity(3, EntityType.PERSON, "Mary", "Mara", "", "")
            )
        )

        fun nonLeakageSnapshot() = VaultSnapshot(
            utterances = listOf(
                Utterance(1, 1, Speaker.USER, "John Doe met Mary in Riverton.",
                    null, 0, 0, Confidence.FUZZY, 0)
            ),
            chapters = listOf(
                Chapter(1, 0, "John Doe arrives", "1990s in Riverton", "John Doe arrives in Riverton.")
            ),
            scenes = listOf(
                Scene(1, 1, "John Doe at the garage", 1990, 1990,
                    "John Doe opened the door for Mary in Riverton.", listOf(1), 0),
                Scene(2, null, "Mary's unbound note", 1991, 1991,
                    "John Doe was here.", emptyList(), 0)
            ),
            entities = listOf(
                Entity(1, EntityType.PERSON, "John Doe", "JD", "", ""),
                Entity(2, EntityType.PERSON, "Mary", "Mara", "", ""),
                Entity(3, EntityType.PLACE, "Riverton", "Milltown", "", "")
            )
        )
    }

    @Test fun longChapterTitleIsExactlyTwoHundredChars() {
        assertEquals(200, longChapterTitle.length)
    }

    @Test fun goldenExportMatchesCheckedInFixture() {
        val markdown = MemoirExporter.export(
            goldenSnapshot(),
            MemoirExportRequest("Renée's Winter", includeAppendix = true),
            exportedAt = 0L
        )
        assertEquals(golden("memoir-golden.md"), markdown)
    }

    @Test fun goldenPseudonymExportMatchesCheckedInFixture() {
        val markdown = MemoirExporter.export(
            goldenSnapshot(),
            MemoirExportRequest("Renée's Winter", usePseudonyms = true, includeAppendix = true),
            exportedAt = 0L
        )
        assertEquals(golden("memoir-golden-pseudonyms.md"), markdown)
    }

    @Test fun emptyVaultExportIsGolden() {
        val markdown = MemoirExporter.export(
            VaultSnapshot(),
            MemoirExportRequest("Empty"),
            exportedAt = 0L
        )
        assertEquals(
            "# Empty\n\n\n---\n\n*Exported 1970-01-01 00:00 UTC · Confidence tags: none recorded " +
                "· Era range: not specified · Pseudonyms: off*\n",
            markdown
        )
        val noFooter = MemoirExporter.export(
            VaultSnapshot(),
            MemoirExportRequest("Empty", includeMetadata = false),
            exportedAt = 0L
        )
        assertEquals("# Empty\n", noFooter)
    }

    // Structural contract (R-16): heading hierarchy and order, independent of the golden
    // bytes, so a formatting change fails here with the shape — not just a byte diff.
    @Test fun structuralContractPinsHeadingHierarchyAndFooterPresence() {
        val markdown = MemoirExporter.export(
            goldenSnapshot(),
            MemoirExportRequest("Renée's Winter", includeAppendix = true),
            exportedAt = 0L
        )
        assertTrue(markdown.startsWith("# Renée's Winter\n"))
        assertTrue(markdown.indexOf("## Early years") < markdown.indexOf("## $longChapterTitle"))
        assertTrue(markdown.indexOf("### Garage morning") < markdown.indexOf("### Leaving town"))
        assertTrue(markdown.contains("## Appendix · Verbatim Sources"))
        assertTrue(markdown.contains("*Exported 1970-01-01 00:00 UTC"))
        assertTrue(markdown.contains("Confidence tags: VERIFIED"))
        assertTrue(markdown.contains("Era range: 1990–2003"))
        assertTrue(markdown.endsWith("Pseudonyms: off*\n"))

        val noAppendix = MemoirExporter.export(
            goldenSnapshot(),
            MemoirExportRequest("Renée's Winter", includeAppendix = false),
            exportedAt = 0L
        )
        assertFalse(noAppendix.contains("## Appendix · Verbatim Sources"))
        assertFalse(noAppendix.contains("John Doe met Renée O'Brien in the garage."))
        val noFooter = MemoirExporter.export(
            goldenSnapshot(),
            MemoirExportRequest("Renée's Winter", includeAppendix = true, includeMetadata = false),
            exportedAt = 0L
        )
        assertFalse(noFooter.contains("Exported"))
        assertFalse(noFooter.contains("Confidence tags:"))
    }

    // R-17: for every entity, the real name appears nowhere in the output, in any case —
    // title, chapter title/era/summary, scene title/body, appendix verbatim, unbound scenes,
    // and selected-chapter mode. The bare first name must not survive either.
    @Test fun nonLeakageCoversEveryRenderedField() {
        val snapshot = nonLeakageSnapshot()
        val request = MemoirExportRequest("John Doe memoir",
            usePseudonyms = true, includeAppendix = true)
        val markdown = MemoirExporter.export(snapshot, request, exportedAt = 0L)
        assertNoRealNameLeaks(snapshot, markdown)

        val selected = MemoirExporter.export(
            snapshot,
            request.copy(chapterId = 1),
            exportedAt = 0L
        )
        assertNoRealNameLeaks(snapshot, selected)
        assertFalse(selected.contains("Mary's unbound note"))
    }

    @Test fun firstNameAndPossessiveAreCoveredByAnUnambiguousAlias() {
        val substitutor = PseudonymSubstitutor(listOf(
            Entity(2, EntityType.PERSON, "Renée O'Brien", "Rosa Quinn", "", "")))
        assertEquals("Rosa said Rosa's car was here.",
            substitutor.apply("Renée said Renée's car was here."))
        assertEquals("ROSA shouted.", substitutor.apply("RENÉE shouted."))
        assertTrue(substitutor.ambiguousFirstNames.isEmpty())
    }

    @Test fun sharedFirstNameIsNeverSubstitutedAndIsReportedInTheFooter() {
        val entities = listOf(
            Entity(1, EntityType.PERSON, "John Doe", "JD", "", ""),
            Entity(2, EntityType.PERSON, "John Smith", "JS", "", ""),
            Entity(3, EntityType.PERSON, "Renée O'Brien", "Rosa Quinn", "", "")
        )
        val substitutor = PseudonymSubstitutor(entities)
        assertEquals(listOf("John"), substitutor.ambiguousFirstNames)
        assertEquals("John met Rosa.", substitutor.apply("John met Renée."))
        assertEquals("JD met JS.", substitutor.apply("John Doe met John Smith."))
        val markdown = MemoirExporter.export(VaultSnapshot(entities = entities),
            MemoirExportRequest("Memoir", usePseudonyms = true, includeMetadata = true), exportedAt = 0L)
        assertTrue(markdown.contains("Shared first names left unsubstituted: John"))
    }

    private fun assertNoRealNameLeaks(snapshot: VaultSnapshot, markdown: String) {
        val lowered = markdown.lowercase(Locale.ROOT)
        snapshot.entities.forEach { entity ->
            assertFalse("Real name leaked: ${entity.realName}",
                lowered.contains(entity.realName.lowercase(Locale.ROOT)))
        }
        assertFalse("Bare first name leaked", lowered.contains("john"))
        assertFalse("Bare first name leaked", markdown.contains("JOHN"))
        assertFalse("Bare name leaked", lowered.contains("mary"))
        assertFalse("Bare first name leaked", lowered.contains("renée"))
        assertFalse("Place name leaked", lowered.contains("riverton"))
        assertTrue(markdown.contains("# JD memoir"))
        assertTrue(markdown.contains("### JD at the garage"))
        assertTrue(markdown.contains("JD opened the door for Mara in Milltown."))
        assertTrue(markdown.contains("> JD met Mara in Milltown."))
        assertTrue(markdown.contains("Pseudonyms: applied"))
    }

    // R-24: same input pins to the same bytes; a different exportedAt changes only the
    // footer line. No production change — the timestamp is a feature, the test pins it.
    @Test fun exportIsDeterministicForAPinnedTimestamp() {
        val request = MemoirExportRequest("Renée's Winter", includeAppendix = true)
        val first = MemoirExporter.export(goldenSnapshot(), request, exportedAt = 0L)
        val second = MemoirExporter.export(goldenSnapshot(), request, exportedAt = 0L)
        assertEquals(first, second)

        val later = MemoirExporter.export(goldenSnapshot(), request, exportedAt = 3_600_000L)
        val firstLines = first.lines()
        val laterLines = later.lines()
        assertEquals(firstLines.size, laterLines.size)
        val differing = firstLines.indices.filter { firstLines[it] != laterLines[it] }
        assertEquals(listOf(firstLines.indexOfFirst { it.contains("Exported ") }), differing)
        assertTrue(later.contains("*Exported 1970-01-01 01:00 UTC"))
    }

    private fun golden(name: String): String =
        requireNotNull(javaClass.classLoader?.getResourceAsStream("golden/$name")) {
            "Missing test resource golden/$name"
        }.bufferedReader(Charsets.UTF_8).use { it.readText() }
}
